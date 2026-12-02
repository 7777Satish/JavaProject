import java.util.*;

/**
 * Turns human-readable assembly instructions into machine-code words.
 */
public class Assembler {

    public AssemblyResult assemble(String source) {
        String[] sourceLines = source.split("\\R");
        List<String> instructions = new ArrayList<String>();
        List<Integer> sourceLineNumbers = new ArrayList<Integer>();
        Map<String, Integer> labels = new HashMap<String, Integer>();

        // First pass: remove comments and remember where labels point.
        for (int i = 0; i < sourceLines.length; i++) {
            int lineNumber = i + 1;
            String line = sourceLines[i].split(";", 2)[0].trim();

            if (line.isEmpty()) {
                continue;
            }

            int colon = line.indexOf(':');
            if (colon != -1) {
                String labelName = line.substring(0, colon).trim().toUpperCase();
                if (labelName.isEmpty() || labelName.contains(" ")) {
                    throw new AssemblerException(lineNumber, "Invalid label: " + labelName);
                }
                if (labels.containsKey(labelName)) {
                    throw new AssemblerException(lineNumber, "Duplicate label: " + labelName);
                }

                labels.put(labelName, instructions.size());
                line = line.substring(colon + 1).trim();
                if (line.isEmpty()) {
                    continue;
                }
            }

            instructions.add(line);
            sourceLineNumbers.add(lineNumber);
        }

        // Second pass: turn each instruction into one machine-code word.
        int[] machineCode = new int[instructions.size()];
        int[] addressToLine = new int[instructions.size()];

        for (int address = 0; address < instructions.size(); address++) {
            int lineNumber = sourceLineNumbers.get(address);
            addressToLine[address] = lineNumber;

            String[] parts = instructions.get(address).split("[,\\s]+");
            Opcode opcode;
            try {
                opcode = Opcode.valueOf(parts[0].toUpperCase());
            } catch (IllegalArgumentException exception) {
                throw new AssemblerException(lineNumber, "Unknown instruction: " + parts[0]);
            }

            machineCode[address] = encodeInstruction(opcode, parts, labels, lineNumber);
        }

        return new AssemblyResult(machineCode, addressToLine, labels);
    }

    private int encodeInstruction(
            Opcode opcode,
            String[] parts,
            Map<String, Integer> labels,
            int lineNumber) {
        switch (opcode) {
            case NOP:
            case RET:
            case HLT:
                requireParts(parts, 1, lineNumber);
                return pack(opcode, 0, 0);

            case JMP:
            case JZ:
            case JNZ:
            case JL:
            case JG:
            case CALL:
            case WAIT:
                requireParts(parts, 2, lineNumber);
                return pack(opcode, 0, parseValue(parts[1], labels, lineNumber));

            case MOV:
            case LD:
            case ST:
            case ADD:
            case SUB:
            case MUL:
            case DIV:
            case MOD:
            case CMP:
                requireParts(parts, 3, lineNumber);
                return pack(opcode, parseRegister(parts[1], lineNumber),
                        parseRegister(parts[2], lineNumber));

            case LDI:
            case ADDI:
            case CMPI:
                requireParts(parts, 3, lineNumber);
                return pack(opcode, parseRegister(parts[1], lineNumber),
                        parseValue(parts[2], labels, lineNumber));

            default:
                throw new IllegalStateException("Instruction is not supported: " + opcode);
        }
    }

    private void requireParts(String[] parts, int expectedCount, int lineNumber) {
        if (parts.length != expectedCount) {
            throw new AssemblerException(lineNumber,
                    parts[0] + " expects " + (expectedCount - 1)
                    + " operand(s), got " + (parts.length - 1));
        }
    }

    private int pack(Opcode opcode, int register, int argument) {
        return ((opcode.code & 0xFF) << 24)
                | ((register & 0xFF) << 16)
                | (argument & 0xFFFF);
    }

    private int parseRegister(String token, int lineNumber) {
        String registerText = token.replace("[", "").replace("]", "").toUpperCase();
        if (!registerText.startsWith("R")) {
            throw new AssemblerException(lineNumber,
                    "Expected register (R0-R31), got: " + token);
        }

        try {
            int registerNumber = Integer.parseInt(registerText.substring(1));
            if (registerNumber < 0 || registerNumber >= VirtualMachine.REG_COUNT) {
                throw new AssemblerException(lineNumber, "Register out of range: " + token);
            }
            return registerNumber;
        } catch (NumberFormatException exception) {
            throw new AssemblerException(lineNumber, "Invalid register: " + token);
        }
    }

    private int parseValue(String token, Map<String, Integer> labels, int lineNumber) {
        String labelName = token.toUpperCase();
        if (labels.containsKey(labelName)) {
            return labels.get(labelName);
        }

        try {
            int value = Integer.decode(token);
            if (value < -32768 || value > 65535) {
                throw new AssemblerException(
                        lineNumber, "Immediate out of 16-bit range: " + token);
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new AssemblerException(lineNumber, "Unknown label or number: " + token);
        }
    }
}
