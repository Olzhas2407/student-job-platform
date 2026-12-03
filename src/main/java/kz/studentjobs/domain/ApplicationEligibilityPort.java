package kz.studentjobs.domain;

/** Required HR check before an application can be submitted. */
public interface ApplicationEligibilityPort {
    void checkBeforeSubmit(String businessKey);
}
