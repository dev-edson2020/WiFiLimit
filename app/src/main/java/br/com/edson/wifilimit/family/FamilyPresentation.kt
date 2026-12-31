package br.com.edson.wifilimit.family

import br.com.edson.wifilimit.domain.family.PairingSecret
import java.time.Instant
import java.util.UUID

/** The invitation is not the login token. Strictly accept the full pair, allowing
 * surrounding clipboard whitespace or Markdown backticks only. Never log it. */
class PairingInput private constructor(val id: UUID, private val secret: String) {
    fun secretForClaim(): String = secret
    override fun toString() = "[CONVITE PROTEGIDO]"
    companion object {
        fun parse(raw: String): PairingInput? {
            val normalized = raw.trim().trim('`').trim()
            val parts = normalized.split(':')
            if (parts.size != 2) return null
            val idText = parts[0].trim()
            val token = parts[1].trim()
            val id = runCatching { UUID.fromString(idText) }.getOrNull() ?: return null
            if (!id.toString().equals(idText, ignoreCase = true) || !PairingSecret.acceptable(token)) return null
            return PairingInput(id, token)
        }
    }
}

data class FamilyCardState(val label: String, val tone: StateTone, val remainingSeconds: Int?, val limitMinutes: Int?)
enum class StateTone { NEUTRAL, POSITIVE, NEGATIVE }

object FamilyPresentation {
    fun card(device: LinkedDevice, now: Instant, fresh: Boolean): FamilyCardState {
        val policy = device.policy
        val confirmation = FamilyOverview.confirmation(device, now)
        val limit = policy?.limitMinutes
        if (!fresh) return FamilyCardState("Sem conexão recente", StateTone.NEUTRAL, null, limit)
        if (confirmation.kind != ConfirmationKind.CONFIRMED) {
            val label = when (confirmation.kind) {
                ConfirmationKind.NOT_CONFIGURED -> "Definir limite"
                ConfirmationKind.WAITING -> "Aguardando confirmação"
                else -> "Sem conexão recente"
            }
            return FamilyCardState(label, StateTone.NEUTRAL, null, limit)
        }
        val extra = policy?.bonus?.takeIf { it.active(now) }?.minutes ?: 0
        val remaining = limit?.let { ((it + extra).coerceAtMost(1440) * 60 - requireNotNull(device.report).usedSeconds).coerceAtLeast(0) }
        return when (confirmation.status) {
            DeviceStatus.COUNTING -> FamilyCardState("Wi-Fi livre", StateTone.POSITIVE, remaining, limit)
            DeviceStatus.BLOCKED -> FamilyCardState("Wi-Fi bloqueado", StateTone.NEGATIVE, remaining, limit)
            DeviceStatus.PAUSED -> FamilyCardState("Sem contagem", StateTone.NEUTRAL, remaining, limit)
            DeviceStatus.INACTIVE -> FamilyCardState("Controle inativo", StateTone.NEUTRAL, remaining, limit)
            else -> FamilyCardState("Verificar aparelho", StateTone.NEGATIVE, remaining, limit)
        }
    }
    fun remainingLabel(seconds: Int): String {
        val minutes = (seconds.coerceAtLeast(0) + 59) / 60
        return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes} min"
    }
}
