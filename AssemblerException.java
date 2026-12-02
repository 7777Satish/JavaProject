/**
 * An error in assembly source, with the source line included in the message.
 */
public class AssemblerException extends RuntimeException {
    public AssemblerException(int lineNumber, String message) {
        super("Line " + lineNumber + ": " + message);
    }
}
