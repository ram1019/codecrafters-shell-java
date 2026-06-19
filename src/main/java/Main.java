import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {

    static class Job {
        int number;
        long pid;
        String command;
        Process process;
        boolean done;

        Job(int number, long pid, String command, Process process) {
            this.number = number;
            this.pid = pid;
            this.command = command;
            this.process = process;
            this.done = false;
        }
    }

    static List<Job> jobTable = new ArrayList<>();

    static int getNextJobNumber() {
        if (jobTable.isEmpty()) return 1;
        int max = 0;
        for (Job j : jobTable) {
            if (j.number > max) max = j.number;
        }
        return max + 1;
    }

    static String getMarker(Job job) {
        int max = 0;
        int secondMax = 0;
        for (Job j : jobTable) {
            if (j.number > max) {
                secondMax = max;
                max = j.number;
            } else if (j.number > secondMax) secondMax = j.number;
        }
        if (job.number == max) return "+";
        if (job.number == secondMax) return "-";
        return " ";
    }

    static String formatJobLine(Job job, String status, boolean showAmpersand) {
        String marker = getMarker(job);
        String statusPadded = String.format("%-24s", status);
        String cmd = job.command + (showAmpersand ? " &" : "");
        return "[" + job.number + "]" + marker + "  " + statusPadded + cmd;
    }

    static void reapJobs() {

        try {
            Thread.sleep(100); // Small delay to allow process states to update
        } catch (Exception e) {
        }

        List<Job> toRemove = new ArrayList<>();
        for (Job job : jobTable) {
            if (!job.process.isAlive()) {
                toRemove.add(job);
            }
        }
        for (Job job : toRemove) {
            System.out.println(formatJobLine(job, "Done", false));
            jobTable.remove(job);
        }
    }

    static void printJobs() {

        try {
            Thread.sleep(100); // Small delay to allow process states to update
        } catch (Exception e) {
        }

        for (Job job : jobTable) {
            if (!job.process.isAlive()) {
                job.done = true;
            }
        }
        for (Job job : jobTable) {
            if (job.done) {
                System.out.println(formatJobLine(job, "Done", false));
            } else {
                System.out.println(formatJobLine(job, "Running", true));
            }
        }
        jobTable.removeIf(j -> j.done);
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        while (true) {
            reapJobs();
            System.out.print("$ ");
            String input = scanner.nextLine();

            if (input.trim().isEmpty()) continue;

            if (input.contains("|")) {
                handlePipeline(input);
                continue;
            }

            String[] parts = parseInput(input);
            String command = parts[0];

            if (command.equals("exit")) {
                break;
            } else if (command.equals("echo")) {
                int stdoutIdx = findRedirect(parts, ">");
                if (stdoutIdx == -1) stdoutIdx = findRedirect(parts, "1>");
                boolean appendStdout = false;
                if (stdoutIdx == -1) {
                    stdoutIdx = findRedirect(parts, ">>");
                    appendStdout = true;
                }
                if (stdoutIdx == -1) {
                    stdoutIdx = findRedirect(parts, "1>>");
                    appendStdout = true;
                }
                if (stdoutIdx != -1 && !appendStdout) appendStdout = false;
                int stderrIdx = findRedirect(parts, "2>");
                boolean appendStderr = false;
                if (stderrIdx == -1) {
                    stderrIdx = findRedirect(parts, "2>>");
                    appendStderr = true;
                }

                int firstRedirect = parts.length;
                if (stdoutIdx != -1) firstRedirect = Math.min(firstRedirect, stdoutIdx);
                if (stderrIdx != -1) firstRedirect = Math.min(firstRedirect, stderrIdx);

                List<String> echoArgs = new ArrayList<>();
                for (int i = 1; i < firstRedirect; i++) echoArgs.add(parts[i]);
                String output = String.join(" ", echoArgs);

                if (stdoutIdx != -1) {
                    try {
                        File outFile = new File(parts[stdoutIdx + 1]);
                        if (outFile.getParentFile() != null) outFile.getParentFile().mkdirs();
                        java.io.FileWriter fw = new java.io.FileWriter(outFile, appendStdout);
                        fw.write(output + "\n");
                        fw.close();
                    } catch (Exception e) {
                        System.out.println("Error: " + e.getMessage());
                    }
                } else {
                    System.out.println(output);
                }

                if (stderrIdx != -1) {
                    try {
                        File errFile = new File(parts[stderrIdx + 1]);
                        if (errFile.getParentFile() != null) errFile.getParentFile().mkdirs();
                        new java.io.FileWriter(errFile, appendStderr).close();
                    } catch (Exception e) {
                        System.out.println("Error: " + e.getMessage());
                    }
                }

            } else if (command.equals("pwd")) {
                System.out.println(System.getProperty("user.dir"));
            } else if (command.equals("cd")) {
                if (parts.length < 2) {
                    System.out.println("cd: missing argument");
                } else {
                    String dir = parts[1];
                    if (dir.equals("~")) dir = System.getenv("HOME");
                    File file = new File(dir);
                    if (!file.isAbsolute()) file = new File(System.getProperty("user.dir"), dir);
                    try {
                        if (file.exists() && file.isDirectory()) {
                            System.setProperty("user.dir", file.getCanonicalPath());
                        } else {
                            System.out.println("cd: " + dir + ": No such file or directory");
                        }
                    } catch (Exception e) {
                        System.out.println("cd: " + e.getMessage());
                    }
                }
            } else if (command.equals("type")) {
                String target = parts[1];
                if (isBuiltin(target)) {
                    System.out.println(target + " is a shell builtin");
                } else {
                    String found = findInPath(target);
                    if (found != null) {
                        System.out.println(target + " is " + found);
                    } else {
                        System.out.println(target + ": not found");
                    }
                }
            } else if (command.equals("jobs")) {
                printJobs();
            } else {
                boolean background = false;
                List<String> partsList = new ArrayList<>(List.of(parts));
                if (!partsList.isEmpty() && partsList.get(partsList.size() - 1).equals("&")) {
                    background = true;
                    partsList.remove(partsList.size() - 1);
                    parts = partsList.toArray(new String[0]);
                    command = parts[0];
                }

                String found = findInPath(command);
                if (found != null) {
                    int stdoutIdx = findRedirect(parts, ">");
                    if (stdoutIdx == -1) stdoutIdx = findRedirect(parts, "1>");
                    boolean appendStdout = false;
                    if (stdoutIdx == -1) {
                        stdoutIdx = findRedirect(parts, ">>");
                        appendStdout = true;
                    }
                    if (stdoutIdx == -1) {
                        stdoutIdx = findRedirect(parts, "1>>");
                        appendStdout = true;
                    }
                    if (stdoutIdx != -1 && !appendStdout) appendStdout = false;

                    int stderrIdx = findRedirect(parts, "2>");
                    boolean appendStderr = false;
                    if (stderrIdx == -1) {
                        stderrIdx = findRedirect(parts, "2>>");
                        appendStderr = true;
                    }

                    int firstRedirect = parts.length;
                    if (stdoutIdx != -1) firstRedirect = Math.min(firstRedirect, stdoutIdx);
                    if (stderrIdx != -1) firstRedirect = Math.min(firstRedirect, stderrIdx);
                    int appendIdx = findRedirect(parts, ">>");
                    if (appendIdx == -1) appendIdx = findRedirect(parts, "1>>");
                    if (appendIdx != -1) firstRedirect = Math.min(firstRedirect, appendIdx);

                    try {
                        List<String> cmd = new ArrayList<>();
                        for (int i = 0; i < firstRedirect; i++) cmd.add(parts[i]);
                        ProcessBuilder pb = new ProcessBuilder(cmd);
                        pb.inheritIO();

                        if (stdoutIdx != -1) {
                            File outFile = new File(parts[stdoutIdx + 1]);
                            if (outFile.getParentFile() != null) outFile.getParentFile().mkdirs();
                            pb.redirectOutput(
                                    appendStdout
                                            ? ProcessBuilder.Redirect.appendTo(outFile)
                                            : ProcessBuilder.Redirect.to(outFile));
                        }
                        if (stderrIdx != -1) {
                            File errFile = new File(parts[stderrIdx + 1]);
                            if (errFile.getParentFile() != null) errFile.getParentFile().mkdirs();
                            pb.redirectError(
                                    appendStderr
                                            ? ProcessBuilder.Redirect.appendTo(errFile)
                                            : ProcessBuilder.Redirect.to(errFile));
                        }

                        Process p = pb.start();

                        if (background) {
                            int jobNumber = getNextJobNumber();
                            String cmdString = String.join(" ", cmd);
                            Job job = new Job(jobNumber, p.pid(), cmdString, p);
                            jobTable.add(job);
                            System.out.println("[" + jobNumber + "] " + p.pid());
                        } else {
                            p.waitFor();
                        }
                    } catch (Exception e) {
                        System.out.println("Error: " + e.getMessage());
                    }
                } else {
                    System.out.println(command + ": command not found");
                }
            }
        }
    }

    static void handlePipeline(String input) {
        String[] segments = input.split("\\|");
        List<String[]> commands = new ArrayList<>();
        for (String seg : segments) {
            commands.add(parseInput(seg.trim()));
        }

        boolean hasBuiltin = false;
        for (String[] cmd : commands) {
            if (isBuiltin(cmd[0])) {
                hasBuiltin = true;
                break;
            }
        }

        try {
            if (!hasBuiltin) {
                List<ProcessBuilder> builders = new ArrayList<>();
                for (int i = 0; i < commands.size(); i++) {
                    ProcessBuilder pb = new ProcessBuilder(commands.get(i));
                    pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                    if (i == 0) pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
                    if (i == commands.size() - 1)
                        pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                    builders.add(pb);
                }
                List<Process> processes = ProcessBuilder.startPipeline(builders);
                Process last = processes.get(processes.size() - 1);
                last.waitFor();
                for (Process p : processes) p.destroyForcibly();
                return;
            }

            List<java.io.PipedOutputStream> pipeOuts = new ArrayList<>();
            List<java.io.PipedInputStream> pipeIns = new ArrayList<>();
            for (int i = 0; i < commands.size() - 1; i++) {
                java.io.PipedOutputStream pos = new java.io.PipedOutputStream();
                java.io.PipedInputStream pis = new java.io.PipedInputStream(pos, 65536);
                pipeOuts.add(pos);
                pipeIns.add(pis);
            }

            List<Thread> threads = new ArrayList<>();
            List<Process> processes = new ArrayList<>();

            for (int i = 0; i < commands.size(); i++) {
                String[] cmd = commands.get(i);
                java.io.InputStream cmdIn = (i == 0) ? System.in : pipeIns.get(i - 1);
                java.io.OutputStream cmdOut =
                        (i == commands.size() - 1) ? System.out : pipeOuts.get(i);

                if (isBuiltin(cmd[0])) {
                    final int idx = i;
                    final java.io.InputStream fin = cmdIn;
                    final java.io.OutputStream fout = cmdOut;
                    final String[] fcmd = cmd;

                    Thread t =
                            new Thread(
                                    () -> {
                                        try {
                                            java.io.PrintStream outStream =
                                                    new java.io.PrintStream(fout);
                                            runBuiltin(fcmd, fin, outStream);
                                            outStream.flush();
                                            if (idx < commands.size() - 1) fout.close();
                                        } catch (Exception e) {
                                        }
                                    });
                    threads.add(t);
                    t.start();
                } else {
                    ProcessBuilder pb = new ProcessBuilder(cmd);
                    pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                    if (i == 0) pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
                    else pb.redirectInput(ProcessBuilder.Redirect.PIPE);
                    if (i == commands.size() - 1)
                        pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                    else pb.redirectOutput(ProcessBuilder.Redirect.PIPE);

                    Process p = pb.start();
                    processes.add(p);

                    if (i > 0) {
                        final java.io.InputStream fin = cmdIn;
                        final java.io.OutputStream pstdin = p.getOutputStream();
                        Thread feeder =
                                new Thread(
                                        () -> {
                                            try {
                                                fin.transferTo(pstdin);
                                                pstdin.close();
                                            } catch (Exception e) {
                                            }
                                        });
                        threads.add(feeder);
                        feeder.start();
                    }

                    if (i < commands.size() - 1) {
                        final java.io.InputStream pstdout = p.getInputStream();
                        final java.io.OutputStream fout = cmdOut;
                        Thread feeder =
                                new Thread(
                                        () -> {
                                            try {
                                                pstdout.transferTo(fout);
                                                fout.close();
                                            } catch (Exception e) {
                                            }
                                        });
                        threads.add(feeder);
                        feeder.start();
                    }
                }
            }

            if (!processes.isEmpty()) {
                Process last = processes.get(processes.size() - 1);
                last.waitFor();
                for (Process p : processes) p.destroyForcibly();
            }
            for (Thread t : threads) t.join();
            System.out.flush();

        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }
    }

    static boolean isBuiltin(String cmd) {
        return cmd.equals("echo")
                || cmd.equals("type")
                || cmd.equals("pwd")
                || cmd.equals("cd")
                || cmd.equals("exit")
                || cmd.equals("jobs");
    }

    static void runBuiltin(String[] parts, java.io.InputStream in, java.io.PrintStream out) {
        String command = parts[0];
        if (command.equals("echo")) {
            List<String> echoArgs = new ArrayList<>();
            for (int i = 1; i < parts.length; i++) echoArgs.add(parts[i]);
            out.println(String.join(" ", echoArgs));
        } else if (command.equals("pwd")) {
            out.println(System.getProperty("user.dir"));
        } else if (command.equals("type")) {
            String target = parts[1];
            if (isBuiltin(target)) {
                out.println(target + " is a shell builtin");
            } else {
                String found = findInPath(target);
                if (found != null) out.println(target + " is " + found);
                else out.println(target + ": not found");
            }
        } else if (command.equals("exit")) {
            System.exit(0);
        } else if (command.equals("jobs")) {
            printJobs();
        }
    }

    static String findInPath(String command) {
        String path = System.getenv("PATH");
        if (path == null) return null;
        for (String dir : path.split(":")) {
            File file = new File(dir, command);
            if (file.exists() && file.canExecute()) return file.getAbsolutePath();
        }
        return null;
    }

    static String[] parseInput(String input) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;

        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (inSingleQuote) {
                if (c == '\'') inSingleQuote = false;
                else current.append(c);
            } else if (inDoubleQuote) {
                if (c == '\\') {
                    char next = i + 1 < input.length() ? input.charAt(i + 1) : 0;
                    if (next == '"' || next == '\\') {
                        current.append(next);
                        i++;
                    } else current.append(c);
                } else if (c == '"') inDoubleQuote = false;
                else current.append(c);
            } else {
                if (c == '\\') {
                    i++;
                    if (i < input.length()) current.append(input.charAt(i));
                } else if (c == '\'') inSingleQuote = true;
                else if (c == '"') inDoubleQuote = true;
                else if (c == ' ') {
                    if (current.length() > 0) {
                        tokens.add(current.toString());
                        current.setLength(0);
                    }
                } else current.append(c);
            }
        }
        if (current.length() > 0) tokens.add(current.toString());
        return tokens.toArray(new String[0]);
    }

    static int findRedirect(String[] parts, String op) {
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].equals(op)) return i;
        }
        return -1;
    }
}
