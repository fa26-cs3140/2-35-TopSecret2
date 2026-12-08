package model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class AgentTest {

    @Test
    public void testAgent1() {
        Agent a1 = new Agent(1, 3, "Jack Williams",
                "1998-05-01", "2022-11-12", "sample notes1",
                Agent.Statuses.DEAD);

        assertEquals(1, a1.getAgentID());
        assertEquals(3, a1.getFacilityID());
        assertEquals("Jack Williams", a1.getName());
        assertEquals("1998-05-01", a1.getDate_of_birth());
        assertEquals("2022-11-12", a1.getDate_of_death());
        assertEquals("sample notes1", a1.getNotes());
        assertEquals(Agent.Statuses.DEAD, a1.getStatus());
    }

    @Test
    public void testAgent2() {
        Agent a1 = new Agent(3, "Jack Williams",
                "1998-05-01", "2022-11-12", "sample notes1",
                Agent.Statuses.DEAD);

        assertEquals(-1, a1.getAgentID());
        assertEquals(3, a1.getFacilityID());
        assertEquals("Jack Williams", a1.getName());
        assertEquals("1998-05-01", a1.getDate_of_birth());
        assertEquals("2022-11-12", a1.getDate_of_death());
        assertEquals("sample notes1", a1.getNotes());
        assertEquals(Agent.Statuses.DEAD, a1.getStatus());
    }

    @Test
    public void testAgent3() {
        Agent a1 = new Agent(5, "Jackie Will", "1990-05-01",
                "2022-10-12", "sample notes1", Agent.Statuses.DEAD);

        Agent a2 = new Agent(3, "Jack Williams", "1998-05-01",
                "2022-11-12", "sample notes2", Agent.Statuses.DEAD);

        assertEquals(-1, a1.getAgentID());
        assertEquals(5, a1.getFacilityID());
        assertEquals("Jackie Will", a1.getName());
        assertEquals("1990-05-01", a1.getDate_of_birth());
        assertEquals("2022-10-12", a1.getDate_of_death());
        assertEquals("sample notes1", a1.getNotes());
        assertEquals(Agent.Statuses.DEAD, a1.getStatus());

        assertEquals(-1, a2.getAgentID());
        assertEquals(3, a2.getFacilityID());
        assertEquals("Jack Williams", a2.getName());
        assertEquals("1998-05-01", a2.getDate_of_birth());
        assertEquals("2022-11-12", a2.getDate_of_death());
        assertEquals("sample notes2", a2.getNotes());
        assertEquals(Agent.Statuses.DEAD, a2.getStatus());
    }

    @Test
    public void deadAgentStatusTest1() {
        try {
            Agent a1 = new Agent(5, "Jackie Will", "1990-05-01",
                    null, "sample notes1", Agent.Statuses.DEAD);
            fail();
        } catch (IllegalArgumentException e) {
            assertTrue(true);
        }
    }

    @Test
    public void deadAgentStatusTest2() {
        try {
            Agent a1 = new Agent(5, "Jackie Will", "1990-05-01",
                    null, "sample notes1", Agent.Statuses.DEAD);
            fail();
        } catch (IllegalArgumentException e) {
            assertTrue(true);
        }
    }

    @Test
    public void deadAgentStatusTest3() {
        try {
            Agent a1 = new Agent(5, "Jackie Will", "1990-05-01",
                    null, "sample notes1", Agent.Statuses.DEAD);
            fail();
        } catch (IllegalArgumentException e) {
            assertTrue(true);
        }
    }
}