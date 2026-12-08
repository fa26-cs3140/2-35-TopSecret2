import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;

import static org.junit.jupiter.api.Assertions.*;

// Covers the app entry point: the -h flag prints usage and
// returns, without starting the server or the terminal.
public class TopSecretTest {

    private PrintStream originalOut;
    private ByteArrayOutputStream output;

    @BeforeEach
    public void setUp() {
        originalOut = System.out;
        output = new ByteArrayOutputStream();
        System.setOut(new PrintStream(output));
    }

    @AfterEach
    public void tearDown() {
        System.setOut(originalOut);
    }

    @Test
    public void constructorCreatesTopSecret() {
        assertNotNull(new TopSecret());
    }

    @Test
    public void mainWithHelpFlagPrintsUsageAndReturns() {
        TopSecret.main(new String[]{"-h"});

        String text = output.toString();
        assertTrue(text.contains("Usage: java TopSecret [options]"));
        assertTrue(text.contains("-h"));
        assertTrue(text.contains("-web"));
    }

    @Test
    public void mainWithHelpFlagAmongOtherArgsPrintsUsage() {
        TopSecret.main(new String[]{"-web", "-h"});

        assertTrue(output.toString().contains("Usage: java TopSecret [options]"));
    }
}
