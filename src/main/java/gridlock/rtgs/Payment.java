package gridlock.rtgs;

public record Payment(String id, String from, String to, long amount, Priority priority) {
    public Payment {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("payment id required");
    }

    public static Payment normal(String id, String from, String to, long amount) {
        return new Payment(id, from, to, amount, Priority.NORMAL);
    }
}
