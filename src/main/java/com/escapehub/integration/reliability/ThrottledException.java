package com.escapehub.integration.reliability;

import java.io.IOException;

/** Raised when a request would have to wait longer than allowed for its turn; the request is never sent. */
public class ThrottledException extends IOException {

    private static final long serialVersionUID = 1L;

    /** Creates the exception without any provider detail. */
    public ThrottledException() {
        super("The request was not sent because the rate limit of the external service is reached");
    }
}
