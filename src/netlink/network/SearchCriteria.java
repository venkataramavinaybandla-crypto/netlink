// Role: Enumerates the route search optimisation criteria.
// Inputs: Nothing; fixed constants FASTEST, CHEAPEST, FEWEST_TRANSFERS.
// Output: The criteria value used to pick edge weights and sort alternatives.
// Threats: Null criteria reaching the search, unreachable switch default hiding a new constant.
// Stack: java.lang.Enum
package netlink.network;

public enum SearchCriteria {
    FASTEST,
    CHEAPEST,
    FEWEST_TRANSFERS
}
