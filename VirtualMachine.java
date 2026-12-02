import java.util.*;

/**
 * Runs machine-code instructions and stores the virtual computer's state.
 */
public class VirtualMachine {
    public static final int RAM_SIZE = 4096;
    public static final int REG_COUNT = 32;
    public static final int STACK_START = 3693;
    public static final int KEY_PORT = 3694;
    public static final int RNG_PORT = 3695;
    public static final int VRAM_START = 3696;
    public static final int GRID_SIZE = 20;

    public final int[] ram = new int[RAM_SIZE];
    public final int[] reg = new int[REG_COUNT];
    public final int[] prevReg = new int[REG_COUNT];

    public int pc = 0;
    public int sp = STACK_START;
    public boolean zeroFlag = false;
    public boolean lessFlag = false;
    public boolean halted = false;
    public long cycles = 0;

    private final Random random = new Random();
    private volatile int keyPortValue = 0;

    public void reset() {
        Arrays.fill(ram, 0);
        Arrays.fill(reg, 0);
        Arrays.fill(prevReg, 0);
        pc = 0;
        sp = STACK_START;
        zeroFlag = false;
        lessFlag = false;
        halted = false;
        cycles = 0;
        keyPortValue = 0;
    }

    public void loadProgram(int[] program) {
        reset();
        if (program.length > 2048) {
            throw new IllegalArgumentException("Program exceeds 2048-word code segment.");
        }
        System.arraycopy(program, 0, ram, 0, program.length);
    }

    public void setKeyPort(int keyCode) {
        keyPortValue = keyCode;
        ram[KEY_PORT] = keyCode;
    }

    public int getKeyPort() {
        return keyPortValue;
    }

    public int readMem(int address) {
        checkAddress(address);

        if (address == KEY_PORT) {
            return keyPortValue;
        }
        if (address == RNG_PORT) {
            return random.nextInt(400);
        }
        return ram[address];
    }

    public void writeMem(int address, int value) {
        checkAddress(address);
        ram[address] = value;

        if (address == KEY_PORT) {
            keyPortValue = value;
        }
    }

    private void checkAddress(int address) {
        if (address < 0 || address >= RAM_SIZE) {
            throw new IllegalStateException(
                    "Memory access out of bounds: " + address + " at PC=" + (pc - 1));
        }
    }

    /**
     * Runs one instruction. WAIT returns the number of milliseconds to pause.
     */
    public int step() {
        if (halted) {
            return 0;
        }
        if (pc < 0 || pc >= RAM_SIZE) {
            throw new IllegalStateException("PC out of bounds: " + pc);
        }

        System.arraycopy(reg, 0, prevReg, 0, REG_COUNT);

        int word = ram[pc];
        pc++;

        int opcodeNumber = (word >>> 24) & 0xFF;
        int registerA = (word >>> 16) & 0xFF;
        int unsignedArgument = word & 0xFFFF;
        int signedArgument = (short) unsignedArgument;
        Opcode opcode = Opcode.fromCode(opcodeNumber);
        cycles++;

        switch (opcode) {
            case NOP:
                break;
            case LDI:
                reg[registerA] = signedArgument;
                break;
            case MOV:
                reg[registerA] = reg[unsignedArgument];
                break;
            case LD:
                reg[registerA] = readMem(reg[unsignedArgument]);
                break;
            case ST:
                writeMem(reg[registerA], reg[unsignedArgument]);
                break;
            case ADD:
                reg[registerA] += reg[unsignedArgument];
                break;
            case ADDI:
                reg[registerA] += signedArgument;
                break;
            case SUB:
                reg[registerA] -= reg[unsignedArgument];
                break;
            case MUL:
                reg[registerA] *= reg[unsignedArgument];
                break;
            case DIV:
                if (reg[unsignedArgument] == 0) {
                    throw new IllegalStateException(
                            "Division by zero at PC=" + (pc - 1));
                }
                reg[registerA] /= reg[unsignedArgument];
                break;
            case MOD:
                if (reg[unsignedArgument] == 0) {
                    throw new IllegalStateException(
                            "Modulo by zero at PC=" + (pc - 1));
                }
                reg[registerA] %= reg[unsignedArgument];
                break;
            case CMP:
                zeroFlag = reg[registerA] == reg[unsignedArgument];
                lessFlag = reg[registerA] < reg[unsignedArgument];
                break;
            case CMPI:
                zeroFlag = reg[registerA] == signedArgument;
                lessFlag = reg[registerA] < signedArgument;
                break;
            case JMP:
                pc = unsignedArgument;
                break;
            case JZ:
                if (zeroFlag) {
                    pc = unsignedArgument;
                }
                break;
            case JNZ:
                if (!zeroFlag) {
                    pc = unsignedArgument;
                }
                break;
            case JL:
                if (lessFlag) {
                    pc = unsignedArgument;
                }
                break;
            case JG:
                if (!zeroFlag && !lessFlag) {
                    pc = unsignedArgument;
                }
                break;
            case CALL:
                if (sp < 3096) {
                    throw new IllegalStateException("Stack overflow at PC=" + (pc - 1));
                }
                ram[sp] = pc;
                sp--;
                pc = unsignedArgument;
                break;
            case RET:
                if (sp >= STACK_START) {
                    throw new IllegalStateException("Stack underflow at PC=" + (pc - 1));
                }
                sp++;
                pc = ram[sp];
                break;
            case WAIT:
                return unsignedArgument;
            case HLT:
                halted = true;
                break;
            default:
                throw new IllegalStateException("Instruction is not supported: " + opcode);
        }

        return 0;
    }
}
