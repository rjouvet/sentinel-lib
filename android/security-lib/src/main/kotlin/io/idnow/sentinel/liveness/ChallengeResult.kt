package io.idnow.sentinel.liveness

import io.idnow.sentinel.SecurityFlag

enum class ChallengeType { BLINK, TURN_LEFT, TURN_RIGHT, SMILE }

sealed class ChallengeResult {
    data class Success(val challengeType: ChallengeType) : ChallengeResult()
    data class Failure(val flag: SecurityFlag) : ChallengeResult()
    object Timeout : ChallengeResult()
}
