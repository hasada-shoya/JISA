package com.nttdata.eats.orderinfo.common.logging;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** 業務ログへ出力する識別子と IP アドレスをマスクする。 */
public final class LogDataMasker {

    private LogDataMasker() {}

    public static String pseudonymize(String value) {
        if (value == null || value.isBlank()) {
            return "anonymous";
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 8);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    public static String maskIpAddress(String ipAddress) {
        if (ipAddress == null || ipAddress.isBlank()) {
            return "unknown";
        }
        if (ipAddress.contains(":")) {
            String[] parts = ipAddress.split(":", -1);
            int visibleParts = Math.min(4, parts.length);
            return String.join(":", java.util.Arrays.copyOf(parts, visibleParts)) + "::";
        }
        String[] parts = ipAddress.split("\\.");
        if (parts.length == 4) {
            return parts[0] + "." + parts[1] + "." + parts[2] + ".0";
        }
        return "masked";
    }
}