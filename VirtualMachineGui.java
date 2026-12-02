import java.awt.*;
import java.awt.event.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.text.*;

/**
 * Builds the window and connects its controls to the assembler and VM.
 */
public class VirtualMachineGui {
    private static final Color BACKGROUND = Color.BLACK;
    private static final Color PANEL_BORDER = new Color(55, 55, 55);
    private static final Color FOREGROUND = Color.WHITE;
    private static final Color MUTED = new Color(150, 150, 150);
    private static final Color ERROR_COLOR = new Color(255, 59, 48);
    private static final Font MONOSPACED = new Font(Font.MONOSPACED, Font.PLAIN, 13);
    private static final Font MONOSPACED_BOLD = new Font(Font.MONOSPACED, Font.BOLD, 13);

    private final Assembler assembler = new Assembler();
    private final VirtualMachine vm = new VirtualMachine();

    private JTextArea editor;
    private ScreenPanel screenPanel;
    private JTextArea registerView;
    private JTextArea ramView;
    private JLabel statusLabel;
    private JLabel hudLabel;
    private JButton pauseButton;

    private int[] addressToLine = new int[0];
    private int ramViewOffset = VirtualMachine.VRAM_START;
    private volatile boolean running = false;
    private volatile long runId = 0;

    private final Highlighter.HighlightPainter linePainter =
            new DefaultHighlighter.DefaultHighlightPainter(new Color(45, 45, 45));

    public void launch() {
        JFrame frame = new JFrame("32-Bit Custom ISA Virtual Machine");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.getContentPane().setBackground(BACKGROUND);
        frame.setLayout(new BorderLayout(8, 8));

        JPanel topBar = createTopBar();
        JScrollPane editorPanel = createEditorPanel();
        JPanel centerPanel = createCenterPanel();
        JPanel rightPanel = createRightPanel();
        statusLabel = createStatusLabel();

        frame.add(topBar, BorderLayout.NORTH);
        frame.add(editorPanel, BorderLayout.WEST);
        frame.add(centerPanel, BorderLayout.CENTER);
        frame.add(rightPanel, BorderLayout.EAST);
        frame.add(statusLabel, BorderLayout.SOUTH);

        addKeyboardControls();
        refreshViews();
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    private JPanel createTopBar() {
        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        topBar.setBackground(BACKGROUND);
        topBar.setBorder(new LineBorder(PANEL_BORDER));

        final JComboBox<String> presetBox = new JComboBox<String>(new String[] {
            "Snake (WASD / Arrows)",
            "Bouncing Pixel",
            "Fibonacci -> RAM[2048]"
        });
        styleCombo(presetBox);

        JButton runButton = makeButton("Assemble & Run");
        pauseButton = makeButton("Pause");
        JButton stepButton = makeButton("Step (1)");
        JButton resetButton = makeButton("Reset");

        topBar.add(presetBox);
        topBar.add(runButton);
        topBar.add(pauseButton);
        topBar.add(stepButton);
        topBar.add(resetButton);

        presetBox.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                loadPreset(presetBox.getSelectedIndex(), presetBox.getSelectedItem().toString());
            }
        });

        runButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (assembleAndLoad()) {
                    screenPanel.requestFocusInWindow();
                    startRunLoop();
                }
            }
        });

        pauseButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                togglePause();
            }
        });

        stepButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                stepOnce();
            }
        });

        resetButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                resetVm();
            }
        });

        return topBar;
    }

    private JScrollPane createEditorPanel() {
        editor = new JTextArea(ProgramExamples.SNAKE, 30, 34);
        editor.setBackground(BACKGROUND);
        editor.setForeground(FOREGROUND);
        editor.setCaretColor(FOREGROUND);
        editor.setFont(MONOSPACED);
        editor.setTabSize(4);
        editor.setBorder(new EmptyBorder(6, 8, 6, 8));

        JScrollPane editorScroll = new JScrollPane(editor);
        editorScroll.setBorder(BorderFactory.createTitledBorder(
                new LineBorder(PANEL_BORDER), " ASSEMBLY EDITOR ",
                0, 0, MONOSPACED_BOLD, MUTED));
        editorScroll.setBackground(BACKGROUND);
        return editorScroll;
    }

    private JPanel createCenterPanel() {
        JPanel centerPanel = new JPanel(new BorderLayout(8, 8));
        centerPanel.setBackground(BACKGROUND);
        centerPanel.setBorder(new EmptyBorder(8, 4, 8, 4));

        screenPanel = new ScreenPanel(vm);
        JPanel screenHolder = new JPanel(new GridBagLayout());
        screenHolder.setBackground(BACKGROUND);
        screenHolder.add(screenPanel);

        hudLabel = new JLabel("PC: 0000 | SP: 3693 | Z:0 L:0 | Cycles: 0 | Key[3694]: 0");
        hudLabel.setForeground(FOREGROUND);
        hudLabel.setFont(MONOSPACED_BOLD);
        hudLabel.setHorizontalAlignment(SwingConstants.CENTER);

        JLabel hintLabel = new JLabel(
                "Click screen or press Assemble & Run, then use WASD / Arrows");
        hintLabel.setForeground(MUTED);
        hintLabel.setFont(MONOSPACED);
        hintLabel.setHorizontalAlignment(SwingConstants.CENTER);

        JPanel hudBox = new JPanel(new GridLayout(2, 1, 2, 2));
        hudBox.setBackground(BACKGROUND);
        hudBox.add(hudLabel);
        hudBox.add(hintLabel);

        centerPanel.add(screenHolder, BorderLayout.CENTER);
        centerPanel.add(hudBox, BorderLayout.SOUTH);
        return centerPanel;
    }

    private JPanel createRightPanel() {
        JPanel rightPanel = new JPanel(new BorderLayout(6, 6));
        rightPanel.setBackground(BACKGROUND);
        rightPanel.setPreferredSize(new Dimension(320, 520));

        registerView = new JTextArea(18, 28);
        registerView.setEditable(false);
        registerView.setBackground(BACKGROUND);
        registerView.setForeground(FOREGROUND);
        registerView.setFont(MONOSPACED);
        registerView.setBorder(new EmptyBorder(4, 6, 4, 6));

        JScrollPane registerScroll = new JScrollPane(registerView);
        registerScroll.setBorder(BorderFactory.createTitledBorder(
                new LineBorder(PANEL_BORDER), " REGISTERS (R0-R19) ",
                0, 0, MONOSPACED_BOLD, MUTED));
        registerScroll.setBackground(BACKGROUND);

        JPanel ramSection = new JPanel(new BorderLayout(4, 4));
        ramSection.setBackground(BACKGROUND);

        JPanel jumpBar = new JPanel(new GridLayout(1, 4, 4, 0));
        jumpBar.setBackground(BACKGROUND);
        addRamJumpButton(jumpBar, "Code", 0);
        addRamJumpButton(jumpBar, "Heap", 2048);
        addRamJumpButton(jumpBar, "MMIO", 3690);
        addRamJumpButton(jumpBar, "VRAM", VirtualMachine.VRAM_START);

        ramView = new JTextArea(12, 28);
        ramView.setEditable(false);
        ramView.setBackground(BACKGROUND);
        ramView.setForeground(MUTED);
        ramView.setFont(MONOSPACED);
        ramView.setBorder(new EmptyBorder(4, 6, 4, 6));

        JScrollPane ramScroll = new JScrollPane(ramView);
        ramScroll.setBorder(BorderFactory.createTitledBorder(
                new LineBorder(PANEL_BORDER), " RAM INSPECTOR ",
                0, 0, MONOSPACED_BOLD, MUTED));
        ramScroll.setBackground(BACKGROUND);

        ramSection.add(jumpBar, BorderLayout.NORTH);
        ramSection.add(ramScroll, BorderLayout.CENTER);
        rightPanel.add(registerScroll, BorderLayout.NORTH);
        rightPanel.add(ramSection, BorderLayout.CENTER);
        return rightPanel;
    }

    private void addRamJumpButton(JPanel buttonBar, String label, final int address) {
        JButton button = makeButton(label);
        button.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                ramViewOffset = address;
                refreshViews();
            }
        });
        buttonBar.add(button);
    }

    private JLabel createStatusLabel() {
        JLabel label = new JLabel(" Ready. Press 'Assemble & Run' to boot.");
        label.setForeground(MUTED);
        label.setFont(MONOSPACED);
        label.setBorder(new EmptyBorder(4, 8, 6, 8));
        return label;
    }

    private void loadPreset(int presetNumber, String presetName) {
        stopVm();
        if (presetNumber == 0) {
            editor.setText(ProgramExamples.SNAKE);
        } else if (presetNumber == 1) {
            editor.setText(ProgramExamples.BOUNCE);
        } else {
            editor.setText(ProgramExamples.FIBONACCI);
        }

        editor.setCaretPosition(0);
        editor.getHighlighter().removeAllHighlights();
        vm.reset();
        refreshViews();
        setStatus("Loaded preset: " + presetName, MUTED);
    }

    private void togglePause() {
        if (running) {
            stopVm();
            pauseButton.setText("Resume");
            highlightCurrentLine();
            refreshViews();
            setStatus("Paused at PC=" + vm.pc, FOREGROUND);
        } else if (!vm.halted && addressToLine.length > 0) {
            screenPanel.requestFocusInWindow();
            startRunLoop();
        }
    }

    private void stepOnce() {
        stopVm();
        pauseButton.setText("Resume");
        if (addressToLine.length == 0 || vm.halted) {
            if (!assembleAndLoad()) {
                return;
            }
        }

        try {
            vm.step();
            highlightCurrentLine();
            refreshViews();
            if (vm.halted) {
                setStatus("Halted (HLT) after " + vm.cycles + " cycles.", FOREGROUND);
            } else {
                setStatus("Stepped to PC=" + vm.pc, FOREGROUND);
            }
        } catch (Exception exception) {
            setStatus("Runtime error: " + exception.getMessage(), ERROR_COLOR);
        }
    }

    private void resetVm() {
        stopVm();
        vm.reset();
        addressToLine = new int[0];
        editor.getHighlighter().removeAllHighlights();
        pauseButton.setText("Pause");
        refreshViews();
        setStatus("VM reset.", MUTED);
    }

    private void addKeyboardControls() {
        screenPanel.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                handleKey(event.getKeyCode());
            }
        });

        screenPanel.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                screenPanel.requestFocusInWindow();
            }
        });

        KeyboardFocusManager.getCurrentKeyboardFocusManager()
                .addKeyEventDispatcher(new KeyEventDispatcher() {
            @Override
            public boolean dispatchKeyEvent(KeyEvent event) {
                if (event.getID() == KeyEvent.KEY_PRESSED && !editor.isFocusOwner()) {
                    return handleKey(event.getKeyCode());
                }
                return false;
            }
        });
    }

    private boolean handleKey(int keyCode) {
        int keyValue = 0;
        switch (keyCode) {
            case KeyEvent.VK_W:
            case KeyEvent.VK_UP:
                keyValue = 1;
                break;
            case KeyEvent.VK_S:
            case KeyEvent.VK_DOWN:
                keyValue = 2;
                break;
            case KeyEvent.VK_A:
            case KeyEvent.VK_LEFT:
                keyValue = 3;
                break;
            case KeyEvent.VK_D:
            case KeyEvent.VK_RIGHT:
                keyValue = 4;
                break;
            default:
                break;
        }

        if (keyValue != 0) {
            vm.setKeyPort(keyValue);
            return true;
        }
        return false;
    }

    private boolean assembleAndLoad() {
        stopVm();
        try {
            AssemblyResult result = assembler.assemble(editor.getText());
            addressToLine = result.addrToLine;
            vm.loadProgram(result.machineCode);
            editor.getHighlighter().removeAllHighlights();
            refreshViews();
            setStatus("Assembled " + result.machineCode.length + " instructions.", FOREGROUND);
            return true;
        } catch (Exception exception) {
            setStatus("Assembler error -> " + exception.getMessage(), ERROR_COLOR);
            return false;
        }
    }

    private void startRunLoop() {
        final long thisRunId = ++runId;
        running = true;
        pauseButton.setText("Pause");
        editor.getHighlighter().removeAllHighlights();
        setStatus("Running...", FOREGROUND);

        Thread cpuThread = new Thread(new Runnable() {
            @Override
            public void run() {
                runInstructions(thisRunId);
            }
        }, "VM-CPU-Thread");
        cpuThread.setDaemon(true);
        cpuThread.start();
    }

    private void runInstructions(final long thisRunId) {
        int batch = 0;
        try {
            while (running && thisRunId == runId && !vm.halted) {
                int sleepMilliseconds = vm.step();
                batch++;

                if (sleepMilliseconds > 0) {
                    batch = 0;
                    SwingUtilities.invokeLater(new Runnable() {
                        @Override
                        public void run() {
                            refreshViews();
                        }
                    });
                    Thread.sleep(sleepMilliseconds);
                } else if (batch >= 4000) {
                    batch = 0;
                    SwingUtilities.invokeLater(new Runnable() {
                        @Override
                        public void run() {
                            refreshViews();
                        }
                    });
                    Thread.sleep(16);
                }
            }

            if (thisRunId == runId && vm.halted) {
                running = false;
                SwingUtilities.invokeLater(new Runnable() {
                    @Override
                    public void run() {
                        pauseButton.setText("Pause");
                        highlightCurrentLine();
                        refreshViews();
                        setStatus("Program halted cleanly (HLT). Cycles: " + vm.cycles, FOREGROUND);
                    }
                });
            }
        } catch (InterruptedException exception) {
            // The run loop can stop while waiting during a WAIT instruction.
        } catch (final Exception exception) {
            running = false;
            SwingUtilities.invokeLater(new Runnable() {
                @Override
                public void run() {
                    pauseButton.setText("Pause");
                    highlightCurrentLine();
                    refreshViews();
                    setStatus("Runtime error: " + exception.getMessage(), ERROR_COLOR);
                }
            });
        }
    }

    private void stopVm() {
        running = false;
        runId++;
    }

    private void highlightCurrentLine() {
        editor.getHighlighter().removeAllHighlights();
        if (vm.pc >= 0 && vm.pc < addressToLine.length) {
            int lineIndex = addressToLine[vm.pc] - 1;
            try {
                int start = editor.getLineStartOffset(lineIndex);
                int end = editor.getLineEndOffset(lineIndex);
                editor.getHighlighter().addHighlight(start, end, linePainter);
            } catch (BadLocationException exception) {
                // The editor may have changed after the program was assembled.
            }
        }
    }

    private void refreshViews() {
        screenPanel.repaint();

        hudLabel.setText(String.format(
                "PC: %04d | SP: %04d | Z:%d L:%d | Cycles: %d | Key: %d",
                vm.pc, vm.sp, vm.zeroFlag ? 1 : 0, vm.lessFlag ? 1 : 0,
                vm.cycles, vm.getKeyPort()));

        StringBuilder registerText = new StringBuilder();
        for (int i = 0; i < 20; i += 2) {
            String firstChanged = vm.reg[i] != vm.prevReg[i] ? "*" : " ";
            String secondChanged = vm.reg[i + 1] != vm.prevReg[i + 1] ? "*" : " ";
            registerText.append(String.format("%sR%-2d=%-6d  %sR%-2d=%-6d%n",
                    firstChanged, i, vm.reg[i],
                    secondChanged, i + 1, vm.reg[i + 1]));
        }
        registerView.setText(registerText.toString());

        StringBuilder memoryText = new StringBuilder();
        int start = Math.max(0, Math.min(ramViewOffset, VirtualMachine.RAM_SIZE - 32));
        for (int address = start; address < start + 32; address += 4) {
            memoryText.append(String.format("%04d: ", address));
            for (int offset = 0; offset < 4; offset++) {
                if (start == 0) {
                    memoryText.append(String.format("%08X ", vm.ram[address + offset]));
                } else {
                    memoryText.append(String.format("%-6d ", vm.ram[address + offset]));
                }
            }
            memoryText.append('\n');
        }
        ramView.setText(memoryText.toString());
    }

    private void setStatus(String message, Color color) {
        statusLabel.setText(" " + message);
        statusLabel.setForeground(color);
    }

    private JButton makeButton(String text) {
        JButton button = new JButton(text);
        button.setBackground(BACKGROUND);
        button.setForeground(FOREGROUND);
        button.setFont(MONOSPACED_BOLD);
        button.setFocusPainted(false);
        button.setOpaque(true);
        button.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(PANEL_BORDER, 1),
                new EmptyBorder(5, 10, 5, 10)));
        return button;
    }

    private void styleCombo(JComboBox<String> comboBox) {
        comboBox.setBackground(BACKGROUND);
        comboBox.setForeground(FOREGROUND);
        comboBox.setFont(MONOSPACED_BOLD);
        comboBox.setFocusable(false);
    }
}
