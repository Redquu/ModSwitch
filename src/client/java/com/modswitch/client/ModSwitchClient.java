package com.modswitch.client;

import com.modswitch.ModSwitch;
import net.fabricmc.api.ClientModInitializer;

import java.io.IOException;

public class ModSwitchClient
		implements ClientModInitializer {

	@Override
	public void onInitializeClient() {

		/*
		 * ModSwitch initialization.
		 *
		 * Pending file operations are never executed directly
		 * inside the Minecraft process.
		 *
		 * If an armed pending queue survived from an earlier
		 * session, start a new standalone helper.
		 *
		 * The helper itself:
		 *
		 *     - waits for this Minecraft process to exit
		 *     - acquires the filesystem execution lock
		 *     - verifies the queued files
		 *     - applies the operations
		 *     - keeps the queue intact if recovery fails
		 *
		 * This also recovers the case where:
		 *
		 *     pending.json was saved
		 *     -> helper failed to start
		 *     -> Minecraft was started again
		 *
		 * No filesystem changes are performed here.
		 */

		recoverPendingChanges();
	}

	/*
	 * ============================================================
	 * RECOVERY
	 * ============================================================
	 */

	private void recoverPendingChanges() {

		try {

			PendingChanges.Loaded loaded =
					PendingChanges.load();

			if (loaded == null) {

				return;
			}

			/*
			 * An unarmed queue is not executable.
			 */
			if (!loaded.armed()) {

				return;
			}

			/*
			 * Nothing remains to execute.
			 */
			if (loaded.operations() == null
					|| loaded.operations().isEmpty()) {

				return;
			}

			/*
			 * Always launch through the same helper path used by
			 * normal Apply Changes.
			 *
			 * The helper waits for the CURRENT Minecraft process
			 * before touching the filesystem.
			 */
			PendingChanges.launchHelper(
					loaded.operations()
			);

		} catch (IOException exception) {

			/*
			 * Do not interrupt Minecraft startup just because the
			 * recovery helper could not be launched.
			 *
			 * pending.json remains intact so the problem can still
			 * be diagnosed and recovered later.
			 */
			ModSwitch.LOGGER.warn(
					"ModSwitch: Could not start recovery helper: "
							+ ErrorMessages.of(
							exception
					)
			);
		} catch (RuntimeException exception) {

			ModSwitch.LOGGER.warn(
					"ModSwitch: Recovery initialization failed: "
							+ ErrorMessages.of(
							exception
					)
			);
		}
	}
}