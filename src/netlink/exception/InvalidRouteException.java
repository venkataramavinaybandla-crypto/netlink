// Role: Signals a route that cannot exist in the network (bad stop order, missing segment).
// Inputs: Failure message and optional cause from route construction or search.
// Output: A checked exception for callers that build or query routes.
// Threats: Accepting a disjoint stop/segment list, silently returning an empty route.
// Stack: netlink.exception.NetLinkException
package netlink.exception;

public class InvalidRouteException extends NetLinkException {

    private static final long serialVersionUID = 1L;

    public InvalidRouteException(String message) {
        super(message);
    }

    public InvalidRouteException(String message, Throwable cause) {
        super(message, cause);
    }
}
