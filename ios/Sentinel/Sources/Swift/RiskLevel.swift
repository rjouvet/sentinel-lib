/// Risk levels in ascending severity order.
///
/// Raw values are a stability contract: low=0 < medium=1 < high=2 < critical=3.
/// The >= comparison in SecurityReport.isBlocked(by:) relies on this ordering.
/// Reordering these values is a breaking change requiring a MAJOR version bump.
public enum RiskLevel: Int, Comparable {
    case low = 0
    case medium = 1
    case high = 2
    case critical = 3

    public static func < (lhs: RiskLevel, rhs: RiskLevel) -> Bool {
        lhs.rawValue < rhs.rawValue
    }
}
