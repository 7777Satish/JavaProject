/**
 * The instructions that the virtual machine understands.
 *
 * Each instruction has a number that is stored in the machine-code word.
 */
public enum Opcode {
    NOP(0x00),
    LDI(0x01),
    MOV(0x02),
    LD(0x03),
    ST(0x04),
    ADD(0x05),
    ADDI(0x06),
    SUB(0x07),
    MUL(0x08),
    DIV(0x09),
    MOD(0x0A),
    CMP(0x0B),
    CMPI(0x0C),
    JMP(0x0D),
    JZ(0x0E),
    JNZ(0x0F),
    JL(0x10),
    JG(0x11),
    CALL(0x12),
    RET(0x13),
    WAIT(0x14),
    HLT(0xFF);

    public final int code;

    Opcode(int code) {
        this.code = code;
    }

    public static Opcode fromCode(int code) {
        for (Opcode opcode : values()) {
            if (opcode.code == code) {
                return opcode;
            }
        }

        throw new IllegalStateException(
                "Invalid opcode: 0x" + Integer.toHexString(code));
    }
}
