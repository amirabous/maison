package com.amy.app.data;

/** A problem we can show to people as it is, in plain words ("Choose a JPG, PNG or WEBP photo."). */
public class AmyError extends Exception {
    public AmyError(String message) {
        super(message);
    }
}
