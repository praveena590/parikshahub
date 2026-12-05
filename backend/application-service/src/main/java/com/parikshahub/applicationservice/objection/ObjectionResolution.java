package com.parikshahub.applicationservice.objection;

/** What the resolve endpoint returns: the objection's final state, plus the refund if one was issued. */
public class ObjectionResolution {

    private final Objection objection;
    private final Refund refund; // null when the objection was rejected

    public ObjectionResolution(Objection objection, Refund refund) {
        this.objection = objection;
        this.refund = refund;
    }

    public Objection getObjection() {
        return objection;
    }

    public Refund getRefund() {
        return refund;
    }
}
