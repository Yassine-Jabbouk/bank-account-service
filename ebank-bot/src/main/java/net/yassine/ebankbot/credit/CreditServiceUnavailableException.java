package net.yassine.ebankbot.credit;

public class CreditServiceUnavailableException extends RuntimeException {
    public CreditServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
