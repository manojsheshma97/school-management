package dev.school;

import org.springframework.stereotype.Component;

/** Writes amounts the Indian way: ₹1,20,000. Templates use it as {@code @rupees.of(amount)}. */
@Component("rupees")
public class Rupees {
    public String of(long amount) {
        return (amount < 0 ? "-₹" : "₹")
                + Long.toString(Math.abs(amount)).replaceAll("(?<=\\d)(?=(\\d\\d)+\\d$)", ",");
    }
}
