package dev.school;

/** Something the person can fix. The message is shown to them. */
class Problem extends RuntimeException {
    Problem(String message) {
        super(message);
    }
}
