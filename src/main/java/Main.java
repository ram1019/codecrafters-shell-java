import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {
    public static void main(String[] args) throws Exception {
        // TODO: Uncomment the code below to pass the first stage

        Scanner sc = new Scanner(System.in);
        String currentDirectory = System.getProperty("user.dir");

        while (true) {
            System.out.print("$ ");
            if (!sc.hasNextLine()) {
                break;
            }
            String command = sc.nextLine();

            List<String> argsList = parseCommandLine(command);
            if (argsList.isEmpty()) {
                continue;
            }

            String cmdName = argsList.get(0);

            if (cmdName.equals("exit")) {
                break;
            } else if (cmdName.equals("echo")) {
                System.out.println(String.join(" ", argsList.subList(1, argsList.size())));
            } else if (cmdName.equals("pwd")) {
                System.out.println(currentDirectory);
            } else if (cmdName.equals("cd")) {
                String path = argsList.size() > 1 ? argsList.get(1) : "~";
                File dir;

                if (path.equals("~")) {
                    dir = new File(System.getenv("HOME"));
                } else if (path.startsWith("/")) {
                    dir = new File(path);
                } else {
                    dir = new File(currentDirectory, path);
                }

                if (dir.exists() && dir.isDirectory()) {
                    currentDirectory = dir.getCanonicalPath();
                } else {
                    System.out.println("cd: " + path + ": No such file or directory");
                }
            } else if (cmdName.equals("type")) {
                if (argsList.size() < 2) {
                    continue;
                }
                String cmd = argsList.get(1);

                if (cmd.equals("echo")
                        || cmd.equals("exit")
                        || cmd.equals("type")
                        || cmd.equals("pwd")) {
                    System.out.println(cmd + " is a shell builtin");
                } else {
                    String path = System.getenv("PATH");
                    String[] directories = path.split(File.pathSeparator);
                    boolean found = false;

                    for (String dir : directories) {
                        File file = new File(dir, cmd);

                        if (file.exists() && file.isFile() && file.canExecute()) {
                            System.out.println(cmd + " is " + file.getAbsolutePath());
                            found = true;
                            break;
                        }
                    }
                    if (!found) {
                        System.out.println(cmd + ": not found");
                    }
                }
            } else {
                String path = System.getenv("PATH");
                String[] directories = path.split(File.pathSeparator);

                File executable = null;

                for (String dir : directories) {
                    File file = new File(dir, cmdName);

                    if (file.exists() && file.isFile() && file.canExecute()) {

                        executable = file;
                        break;
                    }
                }

                if (executable != null) {
                    ProcessBuilder pb = new ProcessBuilder(argsList);

                    pb.environment().put("PATH", System.getenv("PATH"));

                    Process process = pb.start();

                    process.getInputStream().transferTo(System.out);

                    process.waitFor();
                } else {
                    System.out.println(cmdName + ": command not found");
                }
            }
        }
    }

    public static List<String> parseCommandLine(String commandLine) {
        List<String> args = new ArrayList<>();
        StringBuilder currentArg = new StringBuilder();
        boolean inSingleQuotes = false;
        boolean inDoubleQuotes = false;
        boolean escapeNext = false;
        boolean hasContent = false;

        for (int i = 0; i < commandLine.length(); i++) {
            char c = commandLine.charAt(i);
            if (escapeNext) {
                currentArg.append(c);
                escapeNext = false;
                hasContent = true;
            } else if (inSingleQuotes) {
                if (c == '\'') {
                    inSingleQuotes = false;
                    hasContent = true;
                } else {
                    currentArg.append(c);
                }
            } else if (inDoubleQuotes) {
                if (c == '\\') {
                    if (i + 1 < commandLine.length()) {
                        char nextChar = commandLine.charAt(i + 1);
                        if (nextChar == '"'
                                || nextChar == '\\'
                                || nextChar == '$'
                                || nextChar == '`') {
                            currentArg.append(nextChar);
                            i++; // skip nextChar
                        } else {
                            currentArg.append(c);
                        }
                    } else {
                        currentArg.append(c);
                    }
                } else if (c == '"') {
                    inDoubleQuotes = false;
                    hasContent = true;
                } else {
                    currentArg.append(c);
                }
            } else {
                if (c == '\\') {
                    escapeNext = true;
                } else if (c == '\'') {
                    inSingleQuotes = true;
                    hasContent = true;
                } else if (c == '"') {
                    inDoubleQuotes = true;
                    hasContent = true;
                } else if (Character.isWhitespace(c)) {
                    if (currentArg.length() > 0 || hasContent) {
                        args.add(currentArg.toString());
                        currentArg.setLength(0);
                        hasContent = false;
                    }
                } else {
                    currentArg.append(c);
                    hasContent = true;
                }
            }
        }
        if (currentArg.length() > 0 || hasContent) {
            args.add(currentArg.toString());
        }
        return args;
    }
}