package com.tdso.supercapitals.campaign.abilities;

import com.fs.starfarer.api.impl.campaign.abilities.BaseDurationAbility;

/**
 * A one-press button. BaseDurationAbility only turns itself off when its duration timer runs out, and
 * with a zero duration the timer never runs, so the button stays "on" (greyed out) forever after the
 * first press. This turns it off again on the next frame. It also frees buttons stuck in older saves.
 */
public abstract class InstantAbility extends BaseDurationAbility {

    @Override
    public void advance(float amount) {
        super.advance(amount);
        if (turnedOn && activeDaysLeft <= 0f) deactivate();
    }

    /**
     * Vanilla counts an ability as busy whenever getProgressFraction() > 0, and busy abilities can't be
     * used. Subclasses use the progress fill for their own meter (the jump drive's charge), so being
     * "in progress" means only that this button's own press hasn't finished yet.
     */
    @Override
    public boolean isInProgress() {
        return turnedOn && activeDaysLeft > 0f;
    }
}
