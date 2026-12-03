// The JWT is held in memory only. Never print or persist it in the browser.
let accessToken = null;
let expiresIn = null;
let currentApplicationId = null;
let roles = [];

const byId = id => document.getElementById(id);
const loginForm = byId("login-form");
const registrationForm = byId("registration-form");
const loginCard = byId("login-card");
const registrationCard = byId("registration-card");
const identityCard = byId("identity-card");
const mineCard = byId("my-applications-card");
const loginResult = byId("login-result");
const registrationResult = byId("registration-result");
const createResult = byId("create-result");
const submitResult = byId("submit-result");
const applicationList = byId("my-applications");

function correlationId() {
    return window.crypto?.randomUUID?.() || "web-" + Date.now();
}

async function apiRequest(url, {method = "GET", body = null, authenticated = true} = {}) {
    const headers = {"X-Correlation-Id": correlationId()};
    if (body !== null) headers["Content-Type"] = "application/json";
    if (authenticated && accessToken) headers.Authorization = "Bearer " + accessToken;
    try {
        const response = await fetch(url, {
            method, headers, body: body === null ? null : JSON.stringify(body)
        });
        let responseBody = {};
        try { responseBody = await response.json(); } catch (ignored) {}
        return {status: response.status, body: responseBody};
    } catch (ignored) {
        return {status: 0, body: {code: "NETWORK", message: "Cannot reach the server."}};
    }
}

function showResult(element, status, body, extra = "") {
    element.classList.remove("hidden", "success", "error");
    element.classList.add(status >= 200 && status < 300 ? "success" : "error");
    const lines = [status ? "HTTP " + status : "Connection failed"];
    for (const key of ["code", "message", "correlationId", "status"]) {
        if (body?.[key]) lines.push(key + ": " + body[key]);
    }
    if (extra) lines.push(extra);
    element.textContent = lines.join("\n");
}

function selectApplication(application) {
    currentApplicationId = application?.id || null;
    byId("application-id").textContent = currentApplicationId || "not created yet";
    byId("application-status").textContent = application?.status || "-";
}

async function loadApplications() {
    if (!roles.includes("ROLE_STUDENT") || !accessToken) return;
    const requestToken = accessToken;
    const result = await apiRequest("/api/v1/applications/mine");
    if (accessToken !== requestToken) return; // Do not show stale results after logout.
    applicationList.replaceChildren();
    if (result.status !== 200) {
        showResult(applicationList, result.status, result.body);
        return;
    }
    applicationList.classList.remove("success", "error");
    if (!result.body.length) {
        applicationList.textContent = "No applications yet. Create your first one above.";
        return;
    }
    for (const application of result.body) {
        const row = document.createElement("button");
        row.type = "button";
        row.className = "application-row secondary";
        const title = document.createElement("strong");
        title.textContent = application.title;
        const status = document.createElement("span");
        status.textContent = application.status + " · " + application.businessKey;
        row.append(title, status);
        row.addEventListener("click", () => selectApplication(application));
        applicationList.append(row);
    }
}

registrationForm.addEventListener("submit", async event => {
    event.preventDefault();
    const button = registrationForm.querySelector("button[type=submit]");
    button.disabled = true;
    const body = Object.fromEntries(new FormData(registrationForm));
    try {
        const result = await apiRequest("/api/v1/auth/register", {
            method: "POST", body, authenticated: false
        });
        if (result.status === 201) {
            showResult(registrationResult, result.status, result.body,
                "Account created. Log in below as " + result.body.username + ".");
            registrationForm.reset();
            byId("username").value = result.body.username;
            byId("password").focus();
        } else {
            showResult(registrationResult, result.status, result.body);
            byId("register-password").value = "";
        }
    } finally {
        button.disabled = false;
    }
});

async function loadMe() {
    const result = await apiRequest("/api/me");
    if (result.status !== 200) {
        accessToken = null;
        expiresIn = null;
        showResult(loginResult, result.status, result.body);
        return;
    }
    roles = result.body.authorities || [];
    byId("current-username").textContent = result.body.username;
    byId("current-role").textContent = roles.join(", ");
    byId("token-expiry").textContent = expiresIn + " seconds (15 minutes)";
    loginCard.classList.add("hidden");
    registrationCard.classList.add("hidden");
    identityCard.classList.remove("hidden");
    if (roles.includes("ROLE_STUDENT")) {
        selectApplication(null);
        createResult.classList.add("hidden");
        submitResult.classList.add("hidden");
        mineCard.classList.remove("hidden");
        await loadApplications();
    }
}

loginForm.addEventListener("submit", async event => {
    event.preventDefault();
    accessToken = null;
    expiresIn = null;
    const button = loginForm.querySelector("button[type=submit]");
    button.disabled = true;
    try {
        const result = await apiRequest("/api/v1/auth/login", {
            method: "POST", authenticated: false,
            body: {username: byId("username").value, password: byId("password").value}
        });
        byId("password").value = "";
        if (result.status !== 200) {
            showResult(loginResult, result.status, result.body);
            return;
        }
        accessToken = result.body.accessToken;
        expiresIn = result.body.expiresIn;
        loginResult.classList.add("hidden");
        await loadMe();
    } finally {
        button.disabled = false;
    }
});

byId("create-button").addEventListener("click", async () => {
    const title = byId("application-title").value.trim();
    if (!title) {
        showResult(createResult, 400, {code: "VALIDATION", message: "Enter an application title"});
        return;
    }
    const requestToken = accessToken;
    const result = await apiRequest("/api/v1/applications", {
        method: "POST", body: {businessKey: "APP-WEB-" + correlationId(), title}
    });
    if (accessToken !== requestToken) return;
    if (result.status === 201) {
        selectApplication(result.body);
        await loadApplications();
    }
    if (accessToken === requestToken) showResult(createResult, result.status, result.body);
});

byId("submit-button").addEventListener("click", async () => {
    if (!currentApplicationId) {
        showResult(submitResult, 400, {code: "DEMO", message: "Create or select an application first"});
        return;
    }
    const requestToken = accessToken;
    const targetId = currentApplicationId;
    const url = "/api/v1/applications/" + targetId;
    const result = await apiRequest(url + "/submit", {method: "POST"});
    if (accessToken !== requestToken || currentApplicationId !== targetId) return;
    if (result.status === 200) {
        selectApplication(result.body);
        showResult(submitResult, result.status, result.body, "Locked action succeeded.");
    } else if ([403, 422, 503].includes(result.status) && accessToken) {
        const read = await apiRequest(url);
        if (accessToken !== requestToken || currentApplicationId !== targetId) return;
        if (read.status === 200) {
            selectApplication(read.body);
            showResult(submitResult, result.status, result.body, "Row unchanged: " + read.body.status);
        } else {
            showResult(submitResult, result.status, result.body);
        }
    } else {
        showResult(submitResult, result.status, result.body);
    }
});

byId("refresh-applications").addEventListener("click", loadApplications);
byId("logout-button").addEventListener("click", () => {
    // Keep the recruiter-to-manager Lab 5 demo; clear all student-specific data.
    if (roles.includes("ROLE_STUDENT")) {
        selectApplication(null);
        createResult.classList.add("hidden");
        submitResult.classList.add("hidden");
    }
    accessToken = null;
    expiresIn = null;
    roles = [];
    for (const id of ["current-username", "current-role", "token-expiry"]) byId(id).textContent = "-";
    applicationList.replaceChildren();
    identityCard.classList.add("hidden");
    mineCard.classList.add("hidden");
    loginCard.classList.remove("hidden");
    registrationCard.classList.remove("hidden");
    loginForm.reset();
    registrationResult.classList.add("hidden");
    showResult(loginResult, 200, {}, "Logged out. Token removed from memory.");
});
