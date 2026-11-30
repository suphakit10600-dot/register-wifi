package util;

import java.security.SecureRandom;

public final class PasswordGenerator {

    private static final SecureRandom RANDOM =
            new SecureRandom();

    private static final String CHARS =
            "ABCDEFGHJKLMNPQRSTUVWXYZ" +
            "abcdefghijkmnopqrstuvwxyz" +
            "23456789";

    private PasswordGenerator() {
    }

    public static String generate() {

        StringBuilder result =
                new StringBuilder();

        for (int i = 0; i < 8; i++) {

            int index =
                    RANDOM.nextInt(CHARS.length());

            result.append(
                    CHARS.charAt(index));
        }

        return result.toString();
    }
}
