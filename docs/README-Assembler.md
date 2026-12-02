# `Assembler.java` guide

`Assembler` converts readable assembly text into the integer words that the VM
can execute. It uses two passes so that a jump can refer to a label that appears
later in the source.

## `assemble(String source)`

This is the public method called by the GUI.

### First pass: clean lines and find labels

1. Split the source into lines.
2. Remove each line's comment, beginning at `;`.
3. Ignore blank lines.
4. If a line contains a label such as `LOOP:`, save its name and current
   instruction count as its address.
5. Save each remaining instruction and its original source line number.

Labels are converted to uppercase, so `loop` and `LOOP` refer to the same label.
Repeated or malformed labels cause `AssemblerException`.

### Second pass: encode instructions

Each saved instruction is split into its instruction name and operands.
`Opcode.valueOf` checks whether the name is supported. `encodeInstruction`
checks how many operands it needs and parses each register or value.

The result contains:

- The encoded words in `machineCode`.
- Source line numbers in `addressToLine`.
- The labels found during the first pass.

## `encodeInstruction(...)`

The `switch` groups instructions by operand shape:

- `NOP`, `RET`, and `HLT` have no operands.
- Branches, `CALL`, and `WAIT` take one value.
- Register-to-register instructions take two registers.
- `LDI`, `ADDI`, and `CMPI` take a register and a value.

The method delegates operand checks to `requireParts`, `parseRegister`, and
`parseValue`, then calls `pack`.

## `requireParts(...)`

Checks that the instruction has the expected number of words, including the
instruction name. It reports the number of operands expected and received.

## `pack(...)`

Combines the instruction code, first register, and 16-bit argument into one
integer:

```text
instruction code | first register | argument
     8 bits      |     8 bits     | 16 bits
```

## `parseRegister(...)`

Accepts names such as `R0` through `R31`. Brackets are removed first so memory
forms such as `[R2]` can use the same register parser. Invalid names and numbers
outside the register range produce a line-numbered error.

## `parseValue(...)`

First checks whether the text names a label. If not, it parses an integer with
`Integer.decode`, which accepts decimal and prefixed values such as `0x20`.
Values outside `-32768` to `65535` are rejected because the instruction
argument occupies 16 bits.
