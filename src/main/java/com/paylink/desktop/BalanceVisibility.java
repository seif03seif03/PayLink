package com.paylink.desktop;

/** Tracks whether a wallet balance should be shown in the desktop preview. */
public final class BalanceVisibility {

	private boolean visible = true;

	public boolean toggle() {
		visible = !visible;
		return visible;
	}

	public boolean isVisible() {
		return visible;
	}

	public String present(String amount) {
		return visible ? amount : "•••••• ج.م";
	}
}
