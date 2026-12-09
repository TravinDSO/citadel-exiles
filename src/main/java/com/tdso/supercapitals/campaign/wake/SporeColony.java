package com.tdso.supercapitals.campaign.wake;

import com.fs.starfarer.api.impl.campaign.econ.impl.BaseIndustry;

/**
 * The spore colony on an infected colony. It produces and needs nothing; it exists so vanilla tactical
 * bombardment (which targets structures tagged "tactical_bombardment") can aim at the spores and spare the
 * people. WakeScript.sporeColonies sees it disrupted and clears the planet.
 */
public class SporeColony extends BaseIndustry {

    @Override
    public void apply() {
        super.apply(true);
    }

    @Override
    public void unapply() {
        super.unapply();
    }

    @Override
    public boolean isAvailableToBuild() {
        return false;
    }

    @Override
    public boolean showWhenUnavailable() {
        return false;
    }

    @Override
    public boolean canShutDown() {
        return false;
    }

    @Override
    public boolean canUpgrade() {
        return false;
    }

    @Override
    public boolean canDowngrade() {
        return false;
    }

    @Override
    public boolean canImprove() {
        return false;
    }

    @Override
    public boolean canInstallAICores() {
        return false;
    }

    @Override
    public boolean isIndustry() {
        return false;
    }
}
