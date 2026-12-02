import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Highlighter;

public class Main {

    // ======================== 1. ISA / OPCODES ========================

    public enum Opcode {
        NOP(0x00),
        LDI(0x01), MOV(0x02), LD(0x03), ST(0x04),
        ADD(0x05), ADDI(0x06), SUB(0x07), MUL(0x08), DIV(0x09), MOD(0x0A),
        CMP(0x0B), CMPI(0x0C),
        JMP(0x0D), JZ(0x0E), JNZ(0x0F), JL(0x10), JG(0x11),
        CALL(0x12), RET(0x13),
        WAIT(0x14),
        HLT(0xFF);

        public final int code;

        Opcode(int code) {
            this.code = code;
        }

        public static Opcode fromCode(int code) {
            for (Opcode op : values()) {
                if (op.code == code) return op;
            }
            throw new IllegalStateException("Invalid opcode: 0x" + Integer.toHexString(code));
        }
    }

    // ======================== 2. ASSEMBLER ========================

    public static class AssemblerException extends RuntimeException {
        public AssemblerException(int lineNo, String message) {
            super("Line " + lineNo + ": " + message);
        }
    }

    public record AssemblyResult(int[] machineCode, int[] addrToLine, Map<String, Integer> labels) {}

    public static class Assembler {

        public AssemblyResult assemble(String source) {
            String[] rawLines = source.split("\\R");
            List<String> cleanLines = new ArrayList<>();
            List<Integer> lineNumbers = new ArrayList<>();
            Map<String, Integer> labels = new HashMap<>();

            // Pass 1: strip comments, collect labels, map instruction addr -> source line
            for (int i = 0; i < rawLines.length; i++) {
                int lineNo = i + 1;
                String line = rawLines[i].split(";", 2)[0].trim();
                if (line.isEmpty()) continue;

                // Handle label (standalone "LOOP:" or inline "LOOP: LDI R0, 1")
                int colon = line.indexOf(':');
                if (colon != -1) {
                    String labelName = line.substring(0, colon).trim().toUpperCase();
                    if (labelName.isEmpty() || labelName.contains(" ")) {
                        throw new AssemblerException(lineNo, "Invalid label: " + labelName);
                    }
                    if (labels.containsKey(labelName)) {
                        throw new AssemblerException(lineNo, "Duplicate label: " + labelName);
                    }
                    labels.put(labelName, cleanLines.size());
                    line = line.substring(colon + 1).trim();
                    if (line.isEmpty()) continue;
                }

                cleanLines.add(line);
                lineNumbers.add(lineNo);
            }

            // Pass 2: encode each instruction into a 32-bit word [op:8 | regA:8 | arg:16]
            int[] code = new int[cleanLines.size()];
            int[] addrToLine = new int[cleanLines.size()];

            for (int addr = 0; addr < cleanLines.size(); addr++) {
                int lineNo = lineNumbers.get(addr);
                addrToLine[addr] = lineNo;
                String[] tok = cleanLines.get(addr).split("[,\\s]+");

                Opcode op;
                try {
                    op = Opcode.valueOf(tok[0].toUpperCase());
                } catch (IllegalArgumentException e) {
                    throw new AssemblerException(lineNo, "Unknown instruction: " + tok[0]);
                }

                code[addr] = switch (op) {
                    case NOP, RET, HLT -> {
                        requireArgs(tok, 1, lineNo);
                        yield pack(op, 0, 0);
                    }
                    case JMP, JZ, JNZ, JL, JG, CALL, WAIT -> {
                        requireArgs(tok, 2, lineNo);
                        yield pack(op, 0, parseValue(tok[1], labels, lineNo));
                    }
                    case MOV, LD, ST, ADD, SUB, MUL, DIV, MOD, CMP -> {
                        requireArgs(tok, 3, lineNo);
                        yield pack(op, parseReg(tok[1], lineNo), parseReg(tok[2], lineNo));
                    }
                    case LDI, ADDI, CMPI -> {
                        requireArgs(tok, 3, lineNo);
                        yield pack(op, parseReg(tok[1], lineNo), parseValue(tok[2], labels, lineNo));
                    }
                };
            }

            return new AssemblyResult(code, addrToLine, labels);
        }

        private void requireArgs(String[] tok, int expected, int lineNo) {
            if (tok.length != expected) {
                throw new AssemblerException(lineNo,
                        tok[0] + " expects " + (expected - 1) + " operand(s), got " + (tok.length - 1));
            }
        }

        private int pack(Opcode op, int regA, int arg) {
            return ((op.code & 0xFF) << 24)
                 | ((regA    & 0xFF) << 16)
                 | (arg      & 0xFFFF);
        }

        private int parseReg(String token, int lineNo) {
            String clean = token.replace("[", "").replace("]", "").toUpperCase();
            if (!clean.startsWith("R")) {
                throw new AssemblerException(lineNo, "Expected register (R0-R31), got: " + token);
            }
            try {
                int r = Integer.parseInt(clean.substring(1));
                if (r < 0 || r >= VirtualMachine.REG_COUNT) {
                    throw new AssemblerException(lineNo, "Register out of range: " + token);
                }
                return r;
            } catch (NumberFormatException e) {
                throw new AssemblerException(lineNo, "Invalid register: " + token);
            }
        }

        private int parseValue(String token, Map<String, Integer> labels, int lineNo) {
            String key = token.toUpperCase();
            if (labels.containsKey(key)) return labels.get(key);
            try {
                int val = Integer.decode(token);
                if (val < -32768 || val > 65535) {
                    throw new AssemblerException(lineNo, "Immediate out of 16-bit range: " + token);
                }
                return val;
            } catch (NumberFormatException e) {
                throw new AssemblerException(lineNo, "Unknown label or number: " + token);
            }
        }
    }

    // ======================== 3. VIRTUAL MACHINE ========================

    public interface MmioDevice {
        boolean handles(int addr);
        int read(int addr);
        void write(int addr, int value);
    }

    public static class VirtualMachine {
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

        private final List<MmioDevice> devices = new ArrayList<>();

        public int pc = 0;
        public int sp = STACK_START;
        public boolean zeroFlag = false;
        public boolean lessFlag = false;
        public boolean halted = false;
        public long cycles = 0;
        private volatile int keyPortValue = 0;

        public VirtualMachine() {
            // MMIO Keyboard Port (3694)
            devices.add(new MmioDevice() {
                @Override public boolean handles(int addr) { return addr == KEY_PORT; }
                @Override public int read(int addr) { return keyPortValue; }
                @Override public void write(int addr, int value) { keyPortValue = value; }
            });
            // MMIO Hardware RNG Port (3695): returns random 0..399
            devices.add(new MmioDevice() {
                @Override public boolean handles(int addr) { return addr == RNG_PORT; }
                @Override public int read(int addr) { return ThreadLocalRandom.current().nextInt(400); }
                @Override public void write(int addr, int value) { /* read-only */ }
            });
        }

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
            this.keyPortValue = keyCode;
            this.ram[KEY_PORT] = keyCode;
        }

        public int getKeyPort() {
            return keyPortValue;
        }

        public int readMem(int addr) {
            checkAddr(addr);
            for (MmioDevice d : devices) {
                if (d.handles(addr)) return d.read(addr);
            }
            return ram[addr];
        }

        public void writeMem(int addr, int value) {
            checkAddr(addr);
            for (MmioDevice d : devices) {
                if (d.handles(addr)) {
                    d.write(addr, value);
                    ram[addr] = value;
                    return;
                }
            }
            ram[addr] = value;
        }

        private void checkAddr(int addr) {
            if (addr < 0 || addr >= RAM_SIZE) {
                throw new IllegalStateException("Memory access out of bounds: " + addr + " at PC=" + (pc - 1));
            }
        }

        /** Executes 1 instruction. Returns ms to sleep on WAIT, otherwise 0. */
        public int step() {
            if (halted) return 0;
            if (pc < 0 || pc >= RAM_SIZE) {
                throw new IllegalStateException("PC out of bounds: " + pc);
            }

            System.arraycopy(reg, 0, prevReg, 0, REG_COUNT);

            int word = ram[pc++];
            Opcode op = Opcode.fromCode((word >>> 24) & 0xFF);
            int regA = (word >>> 16) & 0xFF;
            int uArg = word & 0xFFFF;
            int sArg = (short) uArg;
            cycles++;

            switch (op) {
                case NOP -> {}
                case LDI -> reg[regA] = sArg;
                case MOV -> reg[regA] = reg[uArg];
                case LD -> reg[regA] = readMem(reg[uArg]);
                case ST -> writeMem(reg[regA], reg[uArg]);
                case ADD -> reg[regA] += reg[uArg];
                case ADDI -> reg[regA] += sArg;
                case SUB -> reg[regA] -= reg[uArg];
                case MUL -> reg[regA] *= reg[uArg];
                case DIV -> {
                    if (reg[uArg] == 0) throw new IllegalStateException("Division by zero at PC=" + (pc - 1));
                    reg[regA] /= reg[uArg];
                }
                case MOD -> {
                    if (reg[uArg] == 0) throw new IllegalStateException("Modulo by zero at PC=" + (pc - 1));
                    reg[regA] %= reg[uArg];
                }
                case CMP -> {
                    zeroFlag = (reg[regA] == reg[uArg]);
                    lessFlag = (reg[regA] < reg[uArg]);
                }
                case CMPI -> {
                    zeroFlag = (reg[regA] == sArg);
                    lessFlag = (reg[regA] < sArg);
                }
                case JMP -> pc = uArg;
                case JZ -> { if (zeroFlag) pc = uArg; }
                case JNZ -> { if (!zeroFlag) pc = uArg; }
                case JL -> { if (lessFlag) pc = uArg; }
                case JG -> { if (!zeroFlag && !lessFlag) pc = uArg; }
                case CALL -> {
                    if (sp < 3096) throw new IllegalStateException("Stack overflow at PC=" + (pc - 1));
                    ram[sp--] = pc;
                    pc = uArg;
                }
                case RET -> {
                    if (sp >= STACK_START) throw new IllegalStateException("Stack underflow at PC=" + (pc - 1));
                    pc = ram[++sp];
                }
                case WAIT -> { return uArg; }
                case HLT -> halted = true;
            }
            return 0;
        }
    }

    // ======================== 4. 20x20 VRAM DISPLAY ========================

    public static class ScreenPanel extends JPanel {
        private static final int CELL = 20;
        private static final Color[] PALETTE = {
            Color.BLACK,             // 0: empty
            new Color(200, 200, 200),// 1: snake body / trail
            Color.WHITE,             // 2: snake head / active pixel
            new Color(255, 59, 48)   // 3: food / alert
        };

        private final VirtualMachine vm;

        public ScreenPanel(VirtualMachine vm) {
            this.vm = vm;
            int size = VirtualMachine.GRID_SIZE * CELL;
            setPreferredSize(new Dimension(size, size));
            setMinimumSize(new Dimension(size, size));
            setBackground(Color.BLACK);
            setBorder(new LineBorder(new Color(60, 60, 60), 1));
            setFocusable(true);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            int n = VirtualMachine.GRID_SIZE;

            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    int val = vm.ram[VirtualMachine.VRAM_START + y * n + x];
                    Color c = (val >= 0 && val < PALETTE.length) ? PALETTE[val] : Color.WHITE;
                    g2.setColor(c);
                    g2.fillRect(x * CELL + 1, y * CELL + 1, CELL - 2, CELL - 2);
                }
            }
        }
    }

    // ======================== 5. DARK-MODE GUI ========================

    private static final Color BG = Color.BLACK;
    private static final Color PANEL_BORDER = new Color(55, 55, 55);
    private static final Color FG = Color.WHITE;
    private static final Color MUTED = new Color(150, 150, 150);
    private static final Color ACCENT_RED = new Color(255, 59, 48);
    private static final Font MONO = new Font(Font.MONOSPACED, Font.PLAIN, 13);
    private static final Font MONO_BOLD = new Font(Font.MONOSPACED, Font.BOLD, 13);

    private final Assembler assembler = new Assembler();
    private final VirtualMachine vm = new VirtualMachine();

    private JTextArea editor;
    private ScreenPanel screenPanel;
    private JTextArea regView;
    private JTextArea ramView;
    private JLabel statusLabel;
    private JLabel hudLabel;
    private JButton pauseBtn;

    private int[] addrToLine = new int[0];
    private int ramViewOffset = VirtualMachine.VRAM_START;
    private volatile boolean running = false;
    private volatile long runId = 0;

    private final Highlighter.HighlightPainter linePainter =
            new DefaultHighlighter.DefaultHighlightPainter(new Color(45, 45, 45));

    public void launch() {
        JFrame frame = new JFrame("32-Bit Custom ISA Virtual Machine");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.getContentPane().setBackground(BG);
        frame.setLayout(new BorderLayout(8, 8));

        // --- TOP TOOLBAR ---
        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        topBar.setBackground(BG);
        topBar.setBorder(new LineBorder(PANEL_BORDER));

        JComboBox<String> presetBox = new JComboBox<>(new String[]{
            "Snake (WASD / Arrows)",
            "Bouncing Pixel",
            "Fibonacci -> RAM[2048]"
        });
        styleCombo(presetBox);

        JButton runBtn = makeButton("Assemble & Run");
        pauseBtn = makeButton("Pause");
        JButton stepBtn = makeButton("Step (1)");
        JButton resetBtn = makeButton("Reset");

        topBar.add(presetBox);
        topBar.add(runBtn);
        topBar.add(pauseBtn);
        topBar.add(stepBtn);
        topBar.add(resetBtn);

        // --- LEFT: ASSEMBLY EDITOR ---
        editor = new JTextArea(SNAKE_ASM, 30, 34);
        editor.setBackground(BG);
        editor.setForeground(FG);
        editor.setCaretColor(FG);
        editor.setFont(MONO);
        editor.setTabSize(4);
        editor.setBorder(new EmptyBorder(6, 8, 6, 8));

        JScrollPane editorScroll = new JScrollPane(editor);
        editorScroll.setBorder(BorderFactory.createTitledBorder(
                new LineBorder(PANEL_BORDER), " ASSEMBLY EDITOR ", 0, 0, MONO_BOLD, MUTED));
        editorScroll.setBackground(BG);

        // --- CENTER: 20x20 DISPLAY + HUD ---
        JPanel centerWrap = new JPanel(new BorderLayout(8, 8));
        centerWrap.setBackground(BG);
        centerWrap.setBorder(new EmptyBorder(8, 4, 8, 4));

        screenPanel = new ScreenPanel(vm);
        JPanel screenHolder = new JPanel(new GridBagLayout());
        screenHolder.setBackground(BG);
        screenHolder.add(screenPanel);

        hudLabel = new JLabel("PC: 0000 | SP: 3693 | Z:0 L:0 | Cycles: 0 | Key[3694]: 0");
        hudLabel.setForeground(FG);
        hudLabel.setFont(MONO_BOLD);
        hudLabel.setHorizontalAlignment(SwingConstants.CENTER);

        JLabel hintLabel = new JLabel("Click screen or press Assemble & Run, then use WASD / Arrows");
        hintLabel.setForeground(MUTED);
        hintLabel.setFont(MONO);
        hintLabel.setHorizontalAlignment(SwingConstants.CENTER);

        JPanel hudBox = new JPanel(new GridLayout(2, 1, 2, 2));
        hudBox.setBackground(BG);
        hudBox.add(hudLabel);
        hudBox.add(hintLabel);

        centerWrap.add(screenHolder, BorderLayout.CENTER);
        centerWrap.add(hudBox, BorderLayout.SOUTH);

        // --- RIGHT: REGISTERS + RAM INSPECTOR ---
        JPanel rightPane = new JPanel(new BorderLayout(6, 6));
        rightPane.setBackground(BG);
        rightPane.setPreferredSize(new Dimension(320, 520));

        regView = new JTextArea(18, 28);
        regView.setEditable(false);
        regView.setBackground(BG);
        regView.setForeground(FG);
        regView.setFont(MONO);
        regView.setBorder(new EmptyBorder(4, 6, 4, 6));
        JScrollPane regScroll = new JScrollPane(regView);
        regScroll.setBorder(BorderFactory.createTitledBorder(
                new LineBorder(PANEL_BORDER), " REGISTERS (R0-R19) ", 0, 0, MONO_BOLD, MUTED));
        regScroll.setBackground(BG);

        JPanel ramSection = new JPanel(new BorderLayout(4, 4));
        ramSection.setBackground(BG);
        JPanel ramJumpBar = new JPanel(new GridLayout(1, 4, 4, 0));
        ramJumpBar.setBackground(BG);
        JButton bCode = makeButton("Code");
        JButton bHeap = makeButton("Heap");
        JButton bMmio = makeButton("MMIO");
        JButton bVram = makeButton("VRAM");
        bCode.addActionListener(e -> { ramViewOffset = 0; refreshViews(); });
        bHeap.addActionListener(e -> { ramViewOffset = 2048; refreshViews(); });
        bMmio.addActionListener(e -> { ramViewOffset = 3690; refreshViews(); });
        bVram.addActionListener(e -> { ramViewOffset = 3696; refreshViews(); });
        ramJumpBar.add(bCode);
        ramJumpBar.add(bHeap);
        ramJumpBar.add(bMmio);
        ramJumpBar.add(bVram);

        ramView = new JTextArea(12, 28);
        ramView.setEditable(false);
        ramView.setBackground(BG);
        ramView.setForeground(MUTED);
        ramView.setFont(MONO);
        ramView.setBorder(new EmptyBorder(4, 6, 4, 6));
        JScrollPane ramScroll = new JScrollPane(ramView);
        ramScroll.setBorder(BorderFactory.createTitledBorder(
                new LineBorder(PANEL_BORDER), " RAM INSPECTOR ", 0, 0, MONO_BOLD, MUTED));
        ramScroll.setBackground(BG);

        ramSection.add(ramJumpBar, BorderLayout.NORTH);
        ramSection.add(ramScroll, BorderLayout.CENTER);

        rightPane.add(regScroll, BorderLayout.NORTH);
        rightPane.add(ramSection, BorderLayout.CENTER);

        // --- BOTTOM STATUS BAR ---
        statusLabel = new JLabel(" Ready. Press 'Assemble & Run' to boot.");
        statusLabel.setForeground(MUTED);
        statusLabel.setFont(MONO);
        statusLabel.setBorder(new EmptyBorder(4, 8, 6, 8));

        // --- WIRE ACTIONS ---
        presetBox.addActionListener(e -> {
            stopVm();
            int idx = presetBox.getSelectedIndex();
            editor.setText(idx == 0 ? SNAKE_ASM : idx == 1 ? BOUNCE_ASM : FIB_ASM);
            editor.setCaretPosition(0);
            editor.getHighlighter().removeAllHighlights();
            vm.reset();
            refreshViews();
            setStatus("Loaded preset: " + presetBox.getSelectedItem(), MUTED);
        });

        runBtn.addActionListener(e -> {
            if (assembleAndLoad()) {
                screenPanel.requestFocusInWindow();
                startRunLoop();
            }
        });

        pauseBtn.addActionListener(e -> {
            if (running) {
                stopVm();
                pauseBtn.setText("Resume");
                highlightCurrentLine();
                refreshViews();
                setStatus("Paused at PC=" + vm.pc, FG);
            } else if (!vm.halted && addrToLine.length > 0) {
                screenPanel.requestFocusInWindow();
                startRunLoop();
            }
        });

        stepBtn.addActionListener(e -> {
            stopVm();
            pauseBtn.setText("Resume");
            if (addrToLine.length == 0 || vm.halted) {
                if (!assembleAndLoad()) return;
            }
            try {
                vm.step();
                highlightCurrentLine();
                refreshViews();
                setStatus(vm.halted ? "Halted (HLT) after " + vm.cycles + " cycles." : "Stepped to PC=" + vm.pc, FG);
            } catch (Exception ex) {
                setStatus("Runtime error: " + ex.getMessage(), ACCENT_RED);
            }
        });

        resetBtn.addActionListener(e -> {
            stopVm();
            vm.reset();
            addrToLine = new int[0];
            editor.getHighlighter().removeAllHighlights();
            pauseBtn.setText("Pause");
            refreshViews();
            setStatus("VM reset.", MUTED);
        });

        // Keyboard input to MMIO Port 3694 (1=Up, 2=Down, 3=Left, 4=Right)
        screenPanel.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                handleKey(e.getKeyCode());
            }
        });
        screenPanel.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                screenPanel.requestFocusInWindow();
            }
        });
        // Also let arrow keys drive the VM globally unless editing text
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(e -> {
            if (e.getID() == KeyEvent.KEY_PRESSED && !editor.isFocusOwner()) {
                return handleKey(e.getKeyCode());
            }
            return false;
        });

        frame.add(topBar, BorderLayout.NORTH);
        frame.add(editorScroll, BorderLayout.WEST);
        frame.add(centerWrap, BorderLayout.CENTER);
        frame.add(rightPane, BorderLayout.EAST);
        frame.add(statusLabel, BorderLayout.SOUTH);

        refreshViews();
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    private boolean handleKey(int code) {
        int mapped = switch (code) {
            case KeyEvent.VK_W, KeyEvent.VK_UP -> 1;
            case KeyEvent.VK_S, KeyEvent.VK_DOWN -> 2;
            case KeyEvent.VK_A, KeyEvent.VK_LEFT -> 3;
            case KeyEvent.VK_D, KeyEvent.VK_RIGHT -> 4;
            default -> 0;
        };
        if (mapped != 0) {
            vm.setKeyPort(mapped);
            return true;
        }
        return false;
    }

    private boolean assembleAndLoad() {
        stopVm();
        try {
            AssemblyResult res = assembler.assemble(editor.getText());
            addrToLine = res.addrToLine();
            vm.loadProgram(res.machineCode());
            editor.getHighlighter().removeAllHighlights();
            refreshViews();
            setStatus("Assembled " + res.machineCode().length + " instructions.", FG);
            return true;
        } catch (Exception ex) {
            setStatus("Assembler error -> " + ex.getMessage(), ACCENT_RED);
            return false;
        }
    }

    private void startRunLoop() {
        long myRunId = ++runId;
        running = true;
        pauseBtn.setText("Pause");
        editor.getHighlighter().removeAllHighlights();
        setStatus("Running...", FG);

        Thread cpuThread = new Thread(() -> {
            int batch = 0;
            try {
                while (running && myRunId == runId && !vm.halted) {
                    int sleepMs = vm.step();
                    batch++;
                    if (sleepMs > 0) {
                        batch = 0;
                        SwingUtilities.invokeLater(this::refreshViews);
                        Thread.sleep(sleepMs);
                    } else if (batch >= 4000) {
                        // Safety throttle so infinite loops without WAIT never starve Swing
                        batch = 0;
                        SwingUtilities.invokeLater(this::refreshViews);
                        Thread.sleep(16);
                    }
                }
                if (myRunId == runId && vm.halted) {
                    running = false;
                    SwingUtilities.invokeLater(() -> {
                        pauseBtn.setText("Pause");
                        highlightCurrentLine();
                        refreshViews();
                        setStatus("Program halted cleanly (HLT). Cycles: " + vm.cycles, FG);
                    });
                }
            } catch (InterruptedException ignored) {
            } catch (Exception ex) {
                running = false;
                SwingUtilities.invokeLater(() -> {
                    pauseBtn.setText("Pause");
                    highlightCurrentLine();
                    refreshViews();
                    setStatus("Runtime error: " + ex.getMessage(), ACCENT_RED);
                });
            }
        }, "VM-CPU-Thread");
        cpuThread.setDaemon(true);
        cpuThread.start();
    }

    private void stopVm() {
        running = false;
        runId++;
    }

    private void highlightCurrentLine() {
        editor.getHighlighter().removeAllHighlights();
        if (vm.pc >= 0 && vm.pc < addrToLine.length) {
            int lineIdx = addrToLine[vm.pc] - 1;
            try {
                int start = editor.getLineStartOffset(lineIdx);
                int end = editor.getLineEndOffset(lineIdx);
                editor.getHighlighter().addHighlight(start, end, linePainter);
            } catch (BadLocationException ignored) {}
        }
    }

    private void refreshViews() {
        screenPanel.repaint();

        hudLabel.setText(String.format("PC: %04d | SP: %04d | Z:%d L:%d | Cycles: %d | Key: %d",
                vm.pc, vm.sp, vm.zeroFlag ? 1 : 0, vm.lessFlag ? 1 : 0, vm.cycles, vm.getKeyPort()));

        StringBuilder rsb = new StringBuilder();
        for (int i = 0; i < 20; i += 2) {
            String m1 = vm.reg[i] != vm.prevReg[i] ? "*" : " ";
            String m2 = vm.reg[i + 1] != vm.prevReg[i + 1] ? "*" : " ";
            rsb.append(String.format("%sR%-2d=%-6d  %sR%-2d=%-6d%n",
                    m1, i, vm.reg[i], m2, i + 1, vm.reg[i + 1]));
        }
        regView.setText(rsb.toString());

        StringBuilder msb = new StringBuilder();
        int start = Math.max(0, Math.min(ramViewOffset, VirtualMachine.RAM_SIZE - 32));
        for (int a = start; a < start + 32; a += 4) {
            msb.append(String.format("%04d: ", a));
            for (int j = 0; j < 4; j++) {
                if (start == 0) {
                    msb.append(String.format("%08X ", vm.ram[a + j]));
                } else {
                    msb.append(String.format("%-6d ", vm.ram[a + j]));
                }
            }
            msb.append('\n');
        }
        ramView.setText(msb.toString());
    }

    private void setStatus(String msg, Color color) {
        statusLabel.setText(" " + msg);
        statusLabel.setForeground(color);
    }

    private JButton makeButton(String text) {
        JButton b = new JButton(text);
        b.setBackground(BG);
        b.setForeground(FG);
        b.setFont(MONO_BOLD);
        b.setFocusPainted(false);
        b.setOpaque(true);
        b.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(PANEL_BORDER, 1),
                new EmptyBorder(5, 10, 5, 10)));
        return b;
    }

    private void styleCombo(JComboBox<String> box) {
        box.setBackground(BG);
        box.setForeground(FG);
        box.setFont(MONO_BOLD);
        box.setFocusable(false);
    }

    // ======================== 6. BUILT-IN ASSEMBLY PROGRAMS ========================

    private static final String SNAKE_ASM = """
            ; === SNAKE IN CUSTOM 32-BIT ASSEMBLY ===
            ; RAM[2048..2447] = Ring buffer of snake cells (0..399)
            ; RAM[3694] = Keyboard (1=W, 2=S, 3=A, 4=D)
            ; RAM[3695] = Hardware RNG (0..399)
            ; RAM[3696..4095] = 20x20 VRAM (0=Black,1=Body,2=Head,3=Food)
            ; R11 = Score

            LDI R7, 20          ; Grid width
            LDI R8, 400         ; Ring buffer capacity
            LDI R9, 2048        ; Ring buffer base addr
            LDI R10, 3696       ; VRAM base addr
            LDI R11, 0          ; Score
            LDI R12, 3694       ; Keyboard MMIO port
            LDI R13, 3695       ; RNG MMIO port

            LDI R2, 10          ; Head X
            LDI R3, 10          ; Head Y
            LDI R4, 4           ; Direction: 4 = Right
            LDI R5, 2           ; Ring head index
            LDI R6, 0           ; Ring tail index

            ; Init 3-tile snake at (8,10), (9,10), (10,10)
            LDI R0, 2048
            LDI R1, 208
            ST [R0], R1
            LDI R0, 3904
            LDI R1, 1
            ST [R0], R1

            LDI R0, 2049
            LDI R1, 209
            ST [R0], R1
            LDI R0, 3905
            LDI R1, 1
            ST [R0], R1

            LDI R0, 2050
            LDI R1, 210
            ST [R0], R1
            LDI R0, 3906
            LDI R1, 2
            ST [R0], R1

            CALL SPAWN_FOOD

            GAME_LOOP:
            WAIT 110            ; Frame delay (ms) & screen repaint
            LDI R16, 0          ; R16 = ateFood flag

            ; --- Read keyboard input (block 180-deg reverse) ---
            LD R0, [R12]
            CMPI R0, 0
            JZ INPUT_DONE
            CMPI R0, 1
            JZ TRY_UP
            CMPI R0, 2
            JZ TRY_DOWN
            CMPI R0, 3
            JZ TRY_LEFT
            CMPI R0, 4
            JZ TRY_RIGHT
            JMP INPUT_DONE

            TRY_UP:
            CMPI R4, 2
            JZ INPUT_DONE
            LDI R4, 1
            JMP INPUT_DONE

            TRY_DOWN:
            CMPI R4, 1
            JZ INPUT_DONE
            LDI R4, 2
            JMP INPUT_DONE

            TRY_LEFT:
            CMPI R4, 4
            JZ INPUT_DONE
            LDI R4, 3
            JMP INPUT_DONE

            TRY_RIGHT:
            CMPI R4, 3
            JZ INPUT_DONE
            LDI R4, 4

            INPUT_DONE:
            ; --- Advance head coordinates ---
            CMPI R4, 1
            JZ MOVE_UP
            CMPI R4, 2
            JZ MOVE_DOWN
            CMPI R4, 3
            JZ MOVE_LEFT
            ADDI R2, 1
            JMP CHECK_WALLS

            MOVE_UP:
            ADDI R3, -1
            JMP CHECK_WALLS

            MOVE_DOWN:
            ADDI R3, 1
            JMP CHECK_WALLS

            MOVE_LEFT:
            ADDI R2, -1

            CHECK_WALLS:
            CMPI R2, 0
            JL GAME_OVER
            CMPI R2, 19
            JG GAME_OVER
            CMPI R3, 0
            JL GAME_OVER
            CMPI R3, 19
            JG GAME_OVER

            ; --- Compute next cell index (R14) & VRAM addr (R15) ---
            MOV R14, R3
            MUL R14, R7
            ADD R14, R2
            MOV R15, R14
            ADD R15, R10

            ; --- Check food vs normal step ---
            LD R0, [R15]
            CMPI R0, 3
            JZ ATE_FOOD

            ; Erase old tail from VRAM
            MOV R0, R9
            ADD R0, R6
            LD R1, [R0]
            ADD R1, R10
            LDI R0, 0
            ST [R1], R0
            ADDI R6, 1
            MOD R6, R8

            ; Self-collision check
            LD R0, [R15]
            CMPI R0, 0
            JNZ GAME_OVER
            JMP ADVANCE_HEAD

            ATE_FOOD:
            ADDI R11, 1         ; Score++
            LDI R16, 1

            ADVANCE_HEAD:
            ; Demote previous head to body color (1)
            MOV R0, R9
            ADD R0, R5
            LD R1, [R0]
            ADD R1, R10
            LDI R0, 1
            ST [R1], R0

            ; Push new head cell onto ring buffer
            ADDI R5, 1
            MOD R5, R8
            MOV R0, R9
            ADD R0, R5
            ST [R0], R14

            ; Draw new head (2)
            LDI R0, 2
            ST [R15], R0

            CMPI R16, 1
            JNZ GAME_LOOP
            CALL SPAWN_FOOD
            JMP GAME_LOOP

            SPAWN_FOOD:
            LD R0, [R13]        ; Random cell 0..399
            MOV R1, R0
            ADD R1, R10         ; VRAM addr
            LD R0, [R1]
            CMPI R0, 0          ; Retry if tile occupied
            JNZ SPAWN_FOOD
            LDI R0, 3
            ST [R1], R0
            RET

            GAME_OVER:
            MOV R0, R9
            ADD R0, R5
            LD R1, [R0]
            ADD R1, R10
            LDI R0, 3           ; Mark crash head red
            ST [R1], R0
            HLT
            """;

    private static final String BOUNCE_ASM = """
            ; === BOUNCING PIXEL ON 20x20 VRAM ===
            LDI R0, 3       ; X
            LDI R1, 7       ; Y
            LDI R2, 1       ; dX
            LDI R3, 1       ; dY
            LDI R4, 20      ; Grid width
            LDI R5, 3696    ; VRAM base
            LDI R6, 2       ; Active dot color
            LDI R7, 1       ; Trail color

            LOOP:
            MOV R8, R1
            MUL R8, R4
            ADD R8, R0
            ADD R8, R5
            ST [R8], R7     ; Leave trail

            ADD R0, R2
            ADD R1, R3

            CMPI R0, 0
            JZ FLIP_X
            CMPI R0, 19
            JZ FLIP_X
            JMP CHECK_Y

            FLIP_X:
            LDI R9, 0
            SUB R9, R2
            MOV R2, R9

            CHECK_Y:
            CMPI R1, 0
            JZ FLIP_Y
            CMPI R1, 19
            JZ FLIP_Y
            JMP DRAW

            FLIP_Y:
            LDI R9, 0
            SUB R9, R3
            MOV R3, R9

            DRAW:
            MOV R8, R1
            MUL R8, R4
            ADD R8, R0
            ADD R8, R5
            ST [R8], R6     ; Draw dot
            WAIT 45
            JMP LOOP
            """;

    private static final String FIB_ASM = """
            ; === FIBONACCI SEQUENCE -> RAM[2048..2062] ===
            ; Click 'Heap' in the RAM Inspector, then hit 'Step (1)'!
            LDI R0, 0       ; prev
            LDI R1, 1       ; curr
            LDI R2, 2048    ; Heap write pointer
            LDI R3, 15      ; Count

            LOOP:
            ST [R2], R0     ; RAM[ptr] = prev
            MOV R4, R0
            ADD R4, R1      ; next = prev + curr
            MOV R0, R1
            MOV R1, R4
            ADDI R2, 1
            ADDI R3, -1
            CMPI R3, 0
            JNZ LOOP
            HLT
            """;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new Main().launch());
    }
}