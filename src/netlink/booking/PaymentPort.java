// Role: Payment gateway port used by BookingService and PassService.
// Inputs: Passenger and amount for charge; payment reference and amount for refund.
// Output: A payment reference String; PaymentFailedException on decline, ValidationException on bad input.
// Threats: Partial charge with no reference, refunding more than was paid, swallowed failures leaving seats held.
// Stack: java.math.BigDecimal, netlink.model.Passenger, netlink.exception.PaymentFailedException, netlink.exception.ValidationException
package netlink.booking;

import java.math.BigDecimal;

import netlink.exception.PaymentFailedException;
import netlink.exception.ValidationException;
import netlink.model.Passenger;

public interface PaymentPort {

    String charge(Passenger passenger, BigDecimal amount) throws PaymentFailedException;

    String refund(String paymentReference, BigDecimal amount) throws ValidationException,
            PaymentFailedException;
}
