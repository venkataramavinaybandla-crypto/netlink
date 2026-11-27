// Role: Enumerates the transport modes and each mode's advance booking window.
// Inputs: Nothing; fixed constants BUS, METRO, TRAM with display name and advance days.
// Output: Display name and advanceBookingDays (Bus 7, Metro 1, Tram 2) for policies and UI.
// Threats: Wrong window per mode, null mode reaching a factory, display text drifting from context.md.
// Stack: java.lang.Enum
package netlink.model;

public enum TransportMode {

    BUS("Bus", 7),
    METRO("Metro", 1),
    TRAM("Tram", 2);

    private final String displayName;
    private final int advanceBookingDays;

    TransportMode(String displayName, int advanceBookingDays) {
        this.displayName = displayName;
        this.advanceBookingDays = advanceBookingDays;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getAdvanceBookingDays() {
        return advanceBookingDays;
    }
}
