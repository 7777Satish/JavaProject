import java.util.*;

/**
 * The results produced by the assembler.
 *
 * The arrays use the same positions: addrToLine tells which source line
 * produced the machine-code instruction at that address.
 */
public class AssemblyResult {
    public final int[] machineCode;
    public final int[] addrToLine;
    public final Map<String, Integer> labels;

    public AssemblyResult(
            int[] machineCode,
            int[] addrToLine,
            Map<String, Integer> labels) {
        this.machineCode = machineCode;
        this.addrToLine = addrToLine;
        this.labels = labels;
    }
}
