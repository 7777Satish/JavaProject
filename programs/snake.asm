LDI R0, 3696     ; addr 0: VRAM pointer
        LDI R1, 3701     ; addr 1: end pointer (3696 + 5)
        LDI R2, 1        ; addr 2: color 1 (white)
LOOP:
        CMP R0, R1       ; addr 3: reached end?
        JZ  DONE         ; addr 4: jump forward to DONE
        ST  [R0], R2     ; addr 5: RAM[R0] = R2
        ADDI R0, 1       ; addr 6: R0++
        JMP LOOP         ; addr 7: jump back to LOOP
DONE:
        HLT              ; addr 8