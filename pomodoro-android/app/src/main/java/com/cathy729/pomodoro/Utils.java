package com.cathy729.pomodoro;

import java.security.MessageDigest;

/**
 * 公共工具方法 — 全项目复用
 */
public class Utils {

    /** SHA-256 哈希 */
    public static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(input.getBytes());
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(input.hashCode());
        }
    }

    /** 判断当前时间是否在指定时段内 */
    public static boolean isInTimeWindow(String windowStart, String windowEnd) {
        if (windowStart == null || windowEnd == null || windowStart.isEmpty() || windowEnd.isEmpty()) {
            return false;
        }
        try {
            int start = Integer.parseInt(windowStart.split(":")[0]) * 60
                      + Integer.parseInt(windowStart.split(":")[1]);
            int end = Integer.parseInt(windowEnd.split(":")[0]) * 60
                    + Integer.parseInt(windowEnd.split(":")[1]);
            java.util.Calendar cal = java.util.Calendar.getInstance();
            int now = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60
                    + cal.get(java.util.Calendar.MINUTE);
            return now >= start && now < end;
        } catch (Exception e) {
            return false;
        }
    }
}
