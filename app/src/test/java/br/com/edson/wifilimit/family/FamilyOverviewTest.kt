package br.com.edson.wifilimit.family

import br.com.edson.wifilimit.domain.WeeklySchedule
import org.junit.Test
import org.junit.Assert.*
import java.time.Instant
import java.util.UUID

class FamilyOverviewTest {
    private val now=Instant.parse("2026-12-29T15:00:00Z")
    private val policy=DevicePolicy(2,120,WeeklySchedule(),true)
    private fun link(child:UUID?=null,revision:Long=2,whenReported:Instant=now,status:DeviceStatus=DeviceStatus.BLOCKED) =
        LinkedDevice(UUID.randomUUID(),FamilyRole.PARENT,child,policy,DeviceReport(revision,10,status,whenReported))
    @Test fun threeChildrenFourDevicesAndUnknownConfirmation() {
        val profiles=listOf("Ana","Lucas","Sofia").map{ChildProfile(UUID.randomUUID(),it)}
        val links=listOf(link(profiles[0].id),link(profiles[0].id,revision=1),link(profiles[1].id,whenReported=now.minusSeconds(121)),link(profiles[2].id,status=DeviceStatus.COUNTING))
        val overview=FamilyOverview.parent(profiles,links,now)
        assertEquals(listOf(2,1,1),overview.children.map{it.devices.size})
        assertEquals(listOf(1,0,0),overview.children.map{it.confirmedBlocked})
        assertEquals(listOf(1,1,0),overview.children.map{it.pendingOrUnknown})
        assertTrue(overview.unassigned.isEmpty())
    }
    @Test fun noProfileIsInventedForUnassignedLink() {
        val unknown=link(UUID.randomUUID())
        val overview=FamilyOverview.parent(emptyList(),listOf(unknown),now)
        assertTrue(overview.children.isEmpty())
        assertEquals(unknown.id,overview.unassigned.single().device.id)
    }
    @Test fun staleOrFutureReportNeverDisplaysBlocked() {
        for(time in listOf(now.minusSeconds(121),now.plusSeconds(1))) {
            val state=FamilyOverview.confirmation(link(whenReported=time),now)
            assertEquals(ConfirmationKind.OFFLINE_OR_STALE,state.kind)
            assertNull(state.status)
        }
    }
    @Test fun duplicateOrChildRoleResponseRejected() {
        val d=link()
        assertThrows(IllegalArgumentException::class.java){FamilyOverview.parent(emptyList(),listOf(d,d),now)}
        assertThrows(IllegalArgumentException::class.java){FamilyOverview.parent(emptyList(),listOf(d.copy(role=FamilyRole.DEVICE)),now)}
    }
    @Test fun policyOnlyWaitingNotConfirmed() {
        val d=link().copy(report=null)
        assertEquals(ConfirmationKind.WAITING,FamilyOverview.confirmation(d,now).kind)
        assertEquals(ConfirmationKind.NOT_CONFIGURED,FamilyOverview.confirmation(d.copy(policy=null),now).kind)
    }
    @Test fun receiveNewRevisionDoesNotApplyOrArmVpn() {
        val id=UUID.randomUUID()
        val c=DeviceCheckpoint(id)
        val incoming=LinkedDevice(id,FamilyRole.DEVICE,null,policy,null)
        val received=c.receive(incoming)
        assertEquals(0L,received.appliedRevision);assertEquals(policy,received.cachedPolicy)
        assertThrows(IllegalArgumentException::class.java){received.reserveReportSequence()}
        val applied=received.confirmApplied(policy)
        assertEquals(2L,applied.appliedRevision)
        assertEquals(1L,applied.reserveReportSequence().reportSequence)
    }
    @Test fun rejectWrongDeviceAndContradictoryRevisionAndIgnoreOld() {
        val id=UUID.randomUUID();val c=DeviceCheckpoint(id,policy,2)
        val incoming=LinkedDevice(id,FamilyRole.DEVICE,null,policy,null)
        assertEquals(c,c.receive(incoming.copy(policy=policy.copy(revision=1))))
        assertThrows(IllegalArgumentException::class.java){c.receive(incoming.copy(id=UUID.randomUUID()))}
        assertThrows(IllegalArgumentException::class.java){c.receive(incoming.copy(policy=policy.copy(limitMinutes=60)))}
        assertThrows(IllegalArgumentException::class.java){c.confirmApplied(policy.copy(revision=3))}
    }
    @Test fun reconnectAndConfirmedRevocationDistinguished() {
        val id=UUID.randomUUID();val c=DeviceCheckpoint(id,policy,2,9)
        val incoming=LinkedDevice(id,FamilyRole.DEVICE,null,policy.copy(revision=3),null)
        val updated=DeviceLinkReconciliation.reconcile(c,listOf(incoming))!!
        assertEquals(2L,updated.appliedRevision)
        assertEquals(3L,updated.cachedPolicy!!.revision)
        assertEquals(9L,updated.reportSequence)
        assertNull(DeviceLinkReconciliation.reconcile(c,emptyList()))
    }
    @Test fun checkpointRoundTripPreservesLargeSequenceAndNoSecrets() {
        val id=UUID.randomUUID()
        val c=DeviceCheckpoint(id,policy,2,9007199254740993L)
        val encoded=DeviceCheckpointStore.encode(c)
        assertEquals(c,DeviceCheckpointStore.decode(encoded))
        assertEquals(c.reportSequence+1,c.reserveReportSequence().reportSequence)
        for(field in listOf("token","ssid","location","child_name")) assertFalse(encoded.contains(field))
        assertThrows(Exception::class.java){DeviceCheckpointStore.decode("""{"link":"$id","seq":"1"}""")}
    }
}
