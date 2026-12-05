package com.parikshahub.applicationservice.objection;

/** Request body for POST /api/objections/{id}/resolve. */
public class ResolveObjectionRequest {

    private boolean upheld;

    public boolean isUpheld() {
        return upheld;
    }

    public void setUpheld(boolean upheld) {
        this.upheld = upheld;
    }
}
