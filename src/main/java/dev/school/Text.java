package dev.school;

/** Checks for what people type. */
final class Text {
    private Text() {
    }

    static String required(String value, String label, int longest) {
        String clean = value == null ? "" : value.strip();
        if (clean.isEmpty()) throw new Problem(label + " is missing.");
        if (clean.length() > longest) throw new Problem(label + " is too long. The limit is " + longest + " characters.");
        return clean;
    }

    static String phone(String value) {
        String digits = value == null ? "" : value.replaceAll("[\\s-]", "").replaceFirst("^(\\+91|0)", "");
        if (!digits.matches("[6-9][0-9]{9}")) throw new Problem("Enter a 10-digit Indian mobile number.");
        return digits;
    }
}
