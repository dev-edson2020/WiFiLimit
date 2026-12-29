package br.com.edson.wifilimit.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ParentNavigationTest {
    @Test fun pinlessEntryUsesDashboard() =
        assertEquals(EntrySurface.DASHBOARD, ParentNavigation.surface(false, false, false))
    @Test fun staleSupervisionWithoutPinDoesNotLock() =
        assertEquals(EntrySurface.DASHBOARD, ParentNavigation.surface(false, false, true))
    @Test fun ordinaryLockedParentUsesAccessNotChildScreen() =
        assertEquals(EntrySurface.PARENT_ACCESS, ParentNavigation.surface(true, false, false))
    @Test fun explicitSupervisionShowsChildOnlyWhileLocked() =
        assertEquals(EntrySurface.SUPERVISED, ParentNavigation.surface(true, false, true))
    @Test fun authenticatedParentAlwaysGetsDashboard() =
        assertEquals(EntrySurface.DASHBOARD, ParentNavigation.surface(true, true, true))
    @Test fun openingFromLimitsReturnsHome() =
        assertEquals(ParentTab.HOME, ParentNavigation.onEntry(ParentTab.LIMITS, true))
    @Test fun inPlaceRecreationKeepsSelectedTab() =
        assertEquals(ParentTab.NETWORK, ParentNavigation.onEntry(ParentTab.NETWORK, false))
    @Test fun lockedScreenCannotNavigateToLimits() =
        assertEquals(ParentTab.HOME, ParentNavigation.select(ParentTab.HOME, ParentTab.LIMITS, EntrySurface.PARENT_ACCESS))
    @Test fun supervisedScreenCannotNavigateToSettings() =
        assertEquals(ParentTab.HOME, ParentNavigation.select(ParentTab.HOME, ParentTab.SETTINGS, EntrySurface.SUPERVISED))
    @Test fun responsibleCanSelectLimits() =
        assertEquals(ParentTab.LIMITS, ParentNavigation.select(ParentTab.HOME, ParentTab.LIMITS, EntrySurface.DASHBOARD))
    @Test fun backFromDetailsReturnsHome() =
        assertEquals(ParentBack.HOME, ParentNavigation.back(ParentTab.NETWORK, false))
    @Test fun backFromProtectedHomeLocks() =
        assertEquals(ParentBack.LOCK, ParentNavigation.back(ParentTab.HOME, true))
    @Test fun backFromUnprotectedHomeExits() =
        assertEquals(ParentBack.EXIT, ParentNavigation.back(ParentTab.HOME, false))
}
