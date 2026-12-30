package com.ppossatto.customer.domain.model;

import java.util.Locale;

/** NIF of a Spanish company: a letter with the kind of company, 7 digits and a control character. */
public record Nif(String value) {

    private static final String FORMAT = "[ABCDEFGHJNPQRSUVW]\\d{7}[0-9A-J]";
    private static final String CONTROL_LETTERS = "JABCDEFGHI";
    private static final String ONLY_DIGIT = "ABEH";
    private static final String ONLY_LETTER = "NPQRSW";

    public Nif {
        value = value.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    /** Not in the constructor: a NIF that is already saved can always be read. */
    public void check() {
        if (!value.matches(FORMAT) || !hasValidControl()) {
            throw new BusinessRuleException("The NIF is not valid. It has to be the one of a company.");
        }
    }

    private boolean hasValidControl() {
        int digit = controlDigit();
        char kind = value.charAt(0);
        char control = value.charAt(8);
        boolean matchesDigit = control == Character.forDigit(digit, 10) && ONLY_LETTER.indexOf(kind) < 0;
        boolean matchesLetter = control == CONTROL_LETTERS.charAt(digit) && ONLY_DIGIT.indexOf(kind) < 0;
        return matchesDigit || matchesLetter;
    }

    /** The digits in odd positions count double, and 14 counts 1 + 4. */
    private int controlDigit() {
        int sum = 0;
        for (int position = 1; position <= 7; position++) {
            int digit = Character.digit(value.charAt(position), 10);
            int counted = position % 2 == 0 ? digit : digit * 2;
            sum += counted / 10 + counted % 10;
        }
        return (10 - sum % 10) % 10;
    }
}
