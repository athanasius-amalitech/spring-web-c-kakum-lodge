package com.kakum.lodge.dto;

final class InputPatterns {

    static final String HAS_TEXT = "(?s).*\\S.*";
    static final String PHONE = "\\+?[0-9][0-9 ]{6,19}";
    static final String PHONE_MESSAGE = "must be 7 to 20 digits or spaces, with an optional +";

    private InputPatterns() {
    }
}
