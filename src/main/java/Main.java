import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;

public class Main {
    private static final Set<String> BUILTINS =
            new HashSet<>(Arrays.asList("echo", "exit", "type", "pwd", "cd", "jobs"));

    private static final List<Job> jobList = new ArrayList<>();

    private static class Job {
        int jobNumber;
        long pid;
        String command;
        String status;
        Process process;

        Job(int jobNumber, long pid, String command, String status, Process process) {
            this.jobNumber = jobNumber;
            this.pid = pid;
            this.command = command;
            this.status = status;
            this.process = process;
        }
    }

    // Assign job number: 1 if table is empty, otherwise max+1
    private static int nextJobNumber() {
        if (jobList.isEmpty()) return 1;
        return jobList.stream().mapToInt(j -> j.jobNumber).max().getAsInt() + 1;
    }

    // Shared reaping logic: detect exited jobs, mark them Done, optionally
    // print every job (for the `jobs` builtin) or only the ones that just
    // became Done (for silent automatic reaping before the prompt), then
    // remove the Done ones from the table. A job's Done line is printed
    // exactly once, by whichever call reaps it first.
    private static void reapJobs(PrintWriter out, boolean printAll) {
        for (Job job : jobList) {
            if (job.process != null && !job.process.isAlive()) {
                job.status = "Done";
            }
        }

        int n = jobList.size();
        for (int idx = 0; idx < n; idx++) {
            Job job = jobList.get(idx);
            if (!printAll && !job.status.equals("Done")) continue;

            String marker;
            if (idx == n - 1) {
                marker = "+";
            } else if (idx == n - 2) {
                marker = "-";
            } else {
                marker = " ";
            }
            String statusField = String.format("%-24s", job.status);
            String displayCommand = job.status.equals("Running") ? job.command + " &" : job.command;
            out.println("[" + job.jobNumber + "]" + marker + "  " + statusField + displayCommand);
        }

        jobList.removeIf(job -> job.status.equals("Done"));
    }

    public static void main(String[] args) throws Exception {
        Scanner sc = new Scanner(System.in);
        String currentDirectory = System.getProperty("user.dir");
        PrintWriter stdout = new PrintWriter(System.out, true);

        while (true) {
            reapJobs(stdout, false);
            System.out.print("$ ");
            if (!sc.hasNextLine()) break;
            String input = sc.nextLine();

            List<String> parsed = parseInput(input);
            if (parsed.size() == 0) continue;

            boolean background = false;
            if (parsed.get(parsed.size() - 1).equals("&")) {
                background = true;
                parsed = new ArrayList<>(parsed.subList(0, parsed.size() - 1));
            }

            if (parsed.size() == 0) continue;

            String outputFile = null;
            String errorFile = null;
            boolean appendOutput = false;
            boolean appendError = false;
            int redirectIndex = -1;

            for (int i = 0; i < parsed.size(); i++) {
                String token = parsed.get(i);

                if (token.equals(">")
                        || token.equals("1>")
                        || token.equals("2>")
                        || token.equals(">>")
                        || token.equals("1>>")
                        || token.equals("2>>")) {
                    redirectIndex = i;

                    if (i + 1 >= parsed.size()) {
                        System.out.println("syntax error: expected file after " + token);
                        redirectIndex = -2; // signal invalid
                        break;
                    }

                    boolean isAppend =
                            token.equals(">>") || token.equals("1>>") || token.equals("2>>");
                    boolean isError = token.equals("2>") || token.equals("2>>");

                    if (isError) {
                        errorFile = parsed.get(i + 1);
                        appendError = isAppend;
                    } else {
                        outputFile = parsed.get(i + 1);
                        appendOutput = isAppend;
                    }
                    break;
                }
            }

            if (redirectIndex == -2) continue;

            if (redirectIndex != -1) {
                parsed = new ArrayList<>(parsed.subList(0, redirectIndex));
            }

            if (parsed.size() == 0) continue;

            PrintWriter writer = null;
            PrintWriter errWriter = null;
            try {
                if (outputFile != null) {
                    writer = new PrintWriter(new FileWriter(outputFile, appendOutput));
                } else {
                    writer = new PrintWriter(System.out, true);
                }

                if (errorFile != null) {
                    errWriter = new PrintWriter(new FileWriter(errorFile, appendError));
                } else {
                    errWriter = new PrintWriter(System.err, true);
                }

                String command = parsed.get(0);

                if (command.equals("exit")) {
                    break;
                } else if (command.equals("echo")) {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 1; i < parsed.size(); i++) {
                        if (i > 1) sb.append(" ");
                        sb.append(parsed.get(i));
                    }
                    writer.println(sb.toString());
                } else if (command.equals("pwd")) {
                    writer.println(currentDirectory);
                } else if (command.equals("cd")) {
                    if (parsed.size() < 2) {
                        errWriter.println("cd: missing argument");
                    } else {
                        String path = parsed.get(1);

                        if (path.equals("~")) {
                            path = System.getenv("HOME");
                        }

                        File dir;
                        if (path.startsWith("/")) {
                            dir = new File(path);
                        } else {
                            dir = new File(currentDirectory, path);
                        }

                        dir = dir.getCanonicalFile();

                        if (dir.exists() && dir.isDirectory()) {
                            currentDirectory = dir.getAbsolutePath();
                        } else {
                            errWriter.println("cd: " + path + ": No such file or directory");
                        }
                    }
                } else if (command.equals("jobs")) {
                    reapJobs(writer, true);
                } else if (command.equals("type")) {
                    if (parsed.size() < 2) {
                        errWriter.println("type: missing argument");
                    } else {
                        String cmd = parsed.get(1);
                        String executablePath = findExecutable(cmd);

                        if (BUILTINS.contains(cmd)) {
                            writer.println(cmd + " is a shell builtin");
                        } else if (executablePath != null) {
                            writer.println(cmd + " is " + executablePath);
                        } else {
                            writer.println(cmd + ": not found");
                        }
                    }
                } else {
                    String executablePath = findExecutable(command);

                    if (executablePath != null) {
                        ProcessBuilder pb = new ProcessBuilder(parsed);

                        if (outputFile != null) {
                            pb.redirectOutput(
                                    appendOutput
                                            ? ProcessBuilder.Redirect.appendTo(new File(outputFile))
                                            : ProcessBuilder.Redirect.to(new File(outputFile)));
                        } else {
                            pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                        }

                        if (errorFile != null) {
                            pb.redirectError(
                                    appendError
                                            ? ProcessBuilder.Redirect.appendTo(new File(errorFile))
                                            : ProcessBuilder.Redirect.to(new File(errorFile)));
                        } else {
                            pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                        }

                        Map<String, String> env = pb.environment();
                        env.put("PATH", System.getenv("PATH"));

                        Process process = pb.start();

                        if (background) {
                            int jobNumber = nextJobNumber();
                            System.out.println("[" + jobNumber + "] " + process.pid());

                            String commandString = String.join(" ", parsed);
                            jobList.add(
                                    new Job(
                                            jobNumber,
                                            process.pid(),
                                            commandString,
                                            "Running",
                                            process));
                        } else {
                            process.waitFor();
                        }
                    } else {
                        errWriter.println(command + ": command not found");
                    }
                }
            } finally {
                if (writer != null) writer.flush();
                if (errWriter != null) errWriter.flush();
                if (outputFile != null && writer != null) writer.close();
                if (errorFile != null && errWriter != null) errWriter.close();
            }
        }
    }

    private static String findExecutable(String command) {
        String path = System.getenv("PATH");
        if (path == null) return null;
        String[] directories = path.split(File.pathSeparator);

        for (String dir : directories) {
            File file = new File(dir, command);

            if (file.exists() && file.canExecute()) {
                return file.getAbsolutePath();
            }
        }
        return null;
    }

    private static List<String> parseInput(String input) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        boolean insideSingleQuotes = false;
        boolean insideDoubleQuotes = false;
        boolean escaped = false;

        for (int i = 0; i < input.length(); i++) {
            char ch = input.charAt(i);

            if (escaped) {
                current.append(ch);
                escaped = false;
            } else if (ch == '\\' && insideDoubleQuotes) {
                if (i + 1 < input.length()) {
                    char next = input.charAt(i + 1);

                    if (next == '"' || next == '\\') {
                        current.append(next);
                        i++;
                    } else {
                        current.append('\\');
                    }
                } else {
                    current.append('\\');
                }
            } else if (ch == '\\' && !insideSingleQuotes && !insideDoubleQuotes) {
                escaped = true;
            } else if (ch == '\'' && !insideDoubleQuotes) {
                insideSingleQuotes = !insideSingleQuotes;
            } else if (ch == '"' && !insideSingleQuotes) {
                insideDoubleQuotes = !insideDoubleQuotes;
            } else if (ch == '>' && !insideSingleQuotes && !insideDoubleQuotes) {

                boolean nextIsAlsoGt = (i + 1 < input.length()) && (input.charAt(i + 1) == '>');

                if (current.toString().equals("1") || current.toString().equals("2")) {

                    String fd = current.toString();
                    current.setLength(0);
                    if (nextIsAlsoGt) {
                        parts.add(fd + ">>");
                        i++;
                    } else {
                        parts.add(fd + ">");
                    }
                } else {
                    if (current.length() > 0) {
                        parts.add(current.toString());
                        current.setLength(0);
                    }
                    if (nextIsAlsoGt) {
                        parts.add(">>");
                        i++;
                    } else {
                        parts.add(">");
                    }
                }
            } else if (ch == '&' && !insideSingleQuotes && !insideDoubleQuotes) {

                if (current.length() > 0) {
                    parts.add(current.toString());
                    current.setLength(0);
                }
                parts.add("&");
            } else if (ch == ' ' && !insideSingleQuotes && !insideDoubleQuotes) {

                if (current.length() > 0) {
                    parts.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(ch);
            }
        }

        if (current.length() > 0) {
            parts.add(current.toString());
        }

        return parts;
    }
}