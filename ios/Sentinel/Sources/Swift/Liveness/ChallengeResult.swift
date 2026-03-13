import Foundation

public enum ChallengeType: CaseIterable {
    case blink, turnLeft, turnRight, smile
}

public enum ChallengeResult {
    case success(ChallengeType)
    case failure(SecurityFlag)
    case timeout
}
