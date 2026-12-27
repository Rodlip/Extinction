package dev.extinction.test;

import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/** Kills a stuck test game instead of letting it hang. */
public class Watchdog implements PreLaunchEntrypoint {
	@Override
	public void onPreLaunch() {
		Thread.ofPlatform().daemon().name("test watchdog").start(() -> {
			try {
				Thread.sleep(Integer.getInteger("extinction.timeout", 170) * 1000L);
			} catch (InterruptedException e) {
				return;
			}
			System.err.println("WATCHDOG: test run exceeded its time limit");
			Thread.getAllStackTraces().forEach((t, trace) -> {
				if (t.getName().contains("Render") || t.getName().contains("Server thread") || t.getName().contains("Test")) {
					System.err.println("--- " + t.getName());
					for (int i = 0; i < Math.min(14, trace.length); i++) System.err.println("    " + trace[i]);
				}
			});
			Runtime.getRuntime().halt(3);
		});
	}
}
