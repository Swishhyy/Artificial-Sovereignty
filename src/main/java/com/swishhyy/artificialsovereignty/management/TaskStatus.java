package com.swishhyy.artificialsovereignty.management;

/** Life cycle of a task on the board. Closed tasks are kept briefly as history. */
public enum TaskStatus {
    OPEN, CLAIMED, DONE, FAILED, CANCELLED;

    public boolean closed() {
        return this == DONE || this == FAILED || this == CANCELLED;
    }
}
