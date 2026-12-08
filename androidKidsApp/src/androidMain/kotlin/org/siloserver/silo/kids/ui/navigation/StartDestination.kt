package org.siloserver.silo.kids.ui.navigation

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.siloserver.silo.kids.data.KidsSettingsStore
import org.siloserver.silo.network.CleartextOriginConsent
import org.siloserver.silo.network.requiresApproval
import org.siloserver.silo.network.ServerRegistry
import org.siloserver.silo.network.TokenManager
import org.siloserver.silo.repository.AuthRepository

/**
 * Where the app opens: the first set-up step this tablet hasn't finished, or
 * Home once it has a server, a sign-in, a child and a grown-up's PIN.
 *
 * The same rules the phone and TV apps start by, without their profile
 * picker: this tablet belongs to one child and always reopens as them.
 */
class StartDestinationResolver(
    private val registry: ServerRegistry,
    private val tokenManager: TokenManager,
    private val authRepository: AuthRepository,
    private val cleartextConsent: CleartextOriginConsent,
    private val settings: KidsSettingsStore,
) {
    /** [background] outlives the call, for refreshes nothing waits on. */
    suspend fun resolve(background: CoroutineScope): String {
        val entry = registry.activeEntry.value ?: return KidsRoute.FIND_SERVER

        // A saved server's API verdict may be stale (the server was updated
        // since); wait, bounded, for a fresh one before anything signed-in runs.
        val contract = withContext(Dispatchers.IO) { authRepository.awaitContractRefreshIfUnsettled() }
        background.launch(Dispatchers.IO) {
            runCatching { authRepository.refreshActiveServerName(knownContract = contract) }
        }

        if (cleartextConsent.requiresApproval(entry.url)) return KidsRoute.FIND_SERVER
        if (tokenManager.getAccessToken().isNullOrBlank()) return KidsRoute.SIGN_IN
        if (tokenManager.getProfileId().isNullOrBlank()) return KidsRoute.PICK_CHILD
        // Signed in but never handed over: the grown-up still has a PIN and limits to choose.
        if (!settings.settings.value.setupComplete) return KidsRoute.SETUP_PIN
        return KidsRoute.HOME
    }
}
