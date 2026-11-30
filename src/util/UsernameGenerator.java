package util;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public final class UsernameGenerator {

    private static final SecureRandom RANDOM =
            new SecureRandom();

    private static final String CHARS =
            "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private UsernameGenerator() {
    }

    public static String generate() {

        StringBuilder result =
                new StringBuilder();

        result.append("U");

        result.append(
                LocalDate.now().format(
                        DateTimeFormatter.ofPattern("yyMM")));

        result.append("_");

        for (int i = 0; i < 5; i++) {

            int index =
                    RANDOM.nextInt(CHARS.length());

            result.append(
                    CHARS.charAt(index));
        }

        return result.toString();
    }
}
