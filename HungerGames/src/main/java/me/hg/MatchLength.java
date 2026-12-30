package me.hg;

enum MatchLength {
    SHORT("Short", 1, 2), MEDIUM("Medium", 1, 1), LONG("Long", 3, 2);

    final String label;
    private final int numerator, denominator;

    MatchLength(String label, int numerator, int denominator) {
        this.label = label;
        this.numerator = numerator;
        this.denominator = denominator;
    }

    int scale(int seconds) {
        if (seconds <= 0) return 0;
        return (int) Math.max(1, Math.min(Integer.MAX_VALUE,
                Math.round((double) seconds * numerator / denominator)));
    }
}
