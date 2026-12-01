package com.deepconnect.ats.common.security;

import java.security.SecureRandom;

public class ActivationCodeGenerator {

    public static String generate(int length) {
        String CHARACTERS = "ABCDEFGHJKL12345abcdMNPQRSTUVWXYZefghijk6789mnpqrstuvwxyz";//we don't include L, l, 0, O and o to avoid confusion for user
        SecureRandom random = new SecureRandom();
        StringBuilder code = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            code.append(CHARACTERS.charAt(random.nextInt(CHARACTERS.length())));
        }
        return code.toString();
    }

}