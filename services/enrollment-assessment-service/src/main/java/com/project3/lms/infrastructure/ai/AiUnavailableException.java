package com.project3.lms.infrastructure.ai;

public class AiUnavailableException extends RuntimeException {

    public AiUnavailableException() {
        super("AI drafting isn't available right now. You can still write the questions yourself.");
    }
}
