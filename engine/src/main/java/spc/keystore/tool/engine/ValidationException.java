// SPDX-FileCopyrightText: 2026 Shashank Vishwanath Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool.engine;

/** Thrown when a request field is invalid. {@code field} names the form field for inline UI errors. */
public final class ValidationException extends Exception {
    public final String field;

    public ValidationException(String field, String message) {
        super(message);
        this.field = field;
    }
}
