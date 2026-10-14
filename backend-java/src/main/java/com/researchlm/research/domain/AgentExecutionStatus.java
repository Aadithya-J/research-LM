package com.researchlm.research.domain;

public enum AgentExecutionStatus {
    PENDING,
    RUNNING,
    COMPLETED,
    FAILED,
    SKIPPED,
    TIMED_OUT,
    RETRYING
}
