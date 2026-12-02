# `Opcode.java` guide

`Opcode` is an enum: a fixed list of named choices. Each choice represents one
instruction that the VM can execute.

For example, `LDI(0x01)` means that the assembly instruction `LDI` is stored
with the number `1` in machine code. The values are kept in one place so the
assembler and VM agree on each instruction's number.

## `code`

This public integer is the numeric code for an instruction. The assembler puts
it in the top byte of a machine-code word.

## `fromCode(int code)`

The VM uses this method to turn the number it read from memory back into an
instruction name. It checks each enum value in order. If no number matches, it
throws an error instead of pretending the word is a valid instruction.

The instruction meanings and operand formats are listed in the main
[project guide](../README.md#instruction-list).
