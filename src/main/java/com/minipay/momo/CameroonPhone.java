package com.minipay.momo;

import com.minipay.domain.Channel;

/** Cameroon mobile numbers: 9 digits starting with 6 (e.g. 650318856), with or without +237. */
public final class CameroonPhone {

    private CameroonPhone() {
    }

    /** "+237 650 31 88 56" / "00237650318856" / "0650318856" -> "650318856". Empty if not a CM mobile. */
    public static String msisdn(String raw) {
        String digits = raw == null ? "" : raw.replaceAll("\\D", "");
        if (digits.startsWith("00")) {
            digits = digits.substring(2);
        }
        while (digits.startsWith("237") && digits.length() > 9) {
            digits = digits.substring(3);
        }
        if (digits.startsWith("0") && digits.length() == 10) {
            digits = digits.substring(1);
        }
        return digits.matches("6\\d{8}") ? digits : "";
    }

    /** Which network a number belongs to, from its prefix. Null if unknown. */
    public static Channel network(String msisdn) {
        if (msisdn == null || msisdn.length() != 9) {
            return null;
        }
        String p2 = msisdn.substring(0, 2);
        int p3 = Integer.parseInt(msisdn.substring(0, 3));
        if (p2.equals("67") || p2.equals("68") || (p3 >= 650 && p3 <= 654)) {
            return Channel.MTN_MOMO;
        }
        if (p2.equals("69") || (p3 >= 655 && p3 <= 659)) {
            return Channel.ORANGE_MONEY;
        }
        return null;
    }

    /** PayUnit's name for each network. */
    public static String gateway(Channel channel) {
        return switch (channel) {
            case MTN_MOMO -> "CM_MTNMOMO";
            case ORANGE_MONEY -> "CM_ORANGE";
            default -> throw new IllegalArgumentException("Not a mobile money channel: " + channel);
        };
    }
}
