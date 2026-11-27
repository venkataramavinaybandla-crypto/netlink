// Role: Registry and factory creating PaymentMethods per PaymentType from a credential.
// Inputs: PaymentType, credential String (UPI id or card number, ignored for WALLET) and a Clock.
// Output: A ready PaymentMethod, or ValidationException for a null/unregistered type or bad credential.
// Threats: Missing registration, credential confusion between instruments, concurrent registry edits.
// Stack: java.util.EnumMap, java.util.Map, java.time.Clock, netlink.model.PaymentType, netlink.exception.ValidationException
package netlink.payment;

import java.time.Clock;
import java.util.EnumMap;
import java.util.Map;

import netlink.exception.ValidationException;
import netlink.model.PaymentType;

public final class PaymentFactory {

    /** Creates one method from the credential and clock; the extensibility seam. */
    public interface Creator {
        PaymentMethod create(String credential, Clock clock) throws ValidationException;
    }

    private final Map<PaymentType, Creator> registry = new EnumMap<>(PaymentType.class);

    public PaymentFactory() {
        this(true);
    }

    /** @param registerDefaults false builds an empty registry so the unregistered-type path is testable. */
    public PaymentFactory(boolean registerDefaults) {
        if (registerDefaults) {
            register(PaymentType.UPI, UpiPayment::new);
            register(PaymentType.CARD, CardPayment::new);
            register(PaymentType.WALLET, (credential, clock) -> new WalletPayment(clock));
        }
    }

    public synchronized void register(PaymentType type, Creator creator) {
        if (type == null || creator == null) {
            throw new IllegalArgumentException("a payment registration needs a type and a creator");
        }
        registry.put(type, creator);
    }

    public synchronized boolean isRegistered(PaymentType type) {
        return type != null && registry.containsKey(type);
    }

    public PaymentMethod create(PaymentType type, String credential, Clock clock) throws ValidationException {
        if (type == null) {
            throw new ValidationException("payment type must not be null");
        }
        if (clock == null) {
            throw new ValidationException("a payment method needs a clock");
        }
        Creator creator;
        synchronized (this) {
            creator = registry.get(type);
        }
        if (creator == null) {
            throw new ValidationException("no payment method registered for type " + type);
        }
        PaymentMethod method = creator.create(credential, clock);
        if (method == null) {
            throw new ValidationException("payment creator produced null for type " + type);
        }
        return method;
    }
}
