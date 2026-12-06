package kwh.PublicCookedFood.notification.service.relay;

/**
 * 채널 메시지 형식: "{receiverId}:{notificationId}".
 */
public record NotificationRelayMessage(Long receiverId, Long notificationId) {

    public String encode() {
        return receiverId + ":" + notificationId;
    }

    public static NotificationRelayMessage decode(String raw) {
        if (raw == null) {
            return null;
        }
        int separator = raw.indexOf(':');
        if (separator <= 0 || separator == raw.length() - 1) {
            return null;
        }
        try {
            return new NotificationRelayMessage(
                    Long.parseLong(raw.substring(0, separator).trim()),
                    Long.parseLong(raw.substring(separator + 1).trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
