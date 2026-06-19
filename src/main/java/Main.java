import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

public class Main {
    private static String currentWorkingDirectory = System.getProperty("user.dir");

    // A list of all known shell builtins for easy lookup
    private static final List<String> BUILTINS = List.of("exit", "echo", "type", "cd", "pwd");

    public static void main(String[] args) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));

        while (true) {
            System.out.print("$ ");
            System.out.flush();
            String input = reader.readLine();

            if (input == null) {
                break; // EOF (Ctrl+D)
            }

            input = input.trim();
            if (input.isEmpty()) {
                continue;
            }

            List<String> parsedArgs = parseArguments(input);
            if (parsedArgs.isEmpty()) {
                continue;
            }

            String command = parsedArgs.get(0);

            // 1. Built-in: exit
            if (command.equals("exit")) {
                System.exit(0);
            } 
            // 2. Built-in: echo
            else if (command.equals("echo")) {
                List<String> echoArgs = parsedArgs.subList(1, parsedArgs.size());
                System.out.println(String.join(" ", echoArgs));
            } 
            // 3. Built-in: pwd
            else if (command.equals("pwd")) {
                System.out.println(currentWorkingDirectory);
            }
            // 4. Built-in: cd
            else if (command.equals("cd")) {
                handleCd(parsedArgs);
            } 
            // 5. Built-in: type (Updated to handle pwd)
            else if (command.equals("type")) {
                handleType(parsedArgs);
            } 
            // 6. External Commands
            else {
                handleExternalCommand(parsedArgs);
            }
        }
    }

    /**
     * Handles the 'type' built-in command.
     */
    private static void handleType(List<String> args) {
        if (args.size() < 2) {
            return;
        }
        String targetCmd = args.get(1);

        // Check if it's a shell builtin
        if (BUILTINS.contains(targetCmd)) {
            System.out.println(targetCmd + " is a shell builtin");
            return;
        }

        // If not a builtin, check the system PATH environment variable
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            String[] paths = pathEnv.split(":");
            for (String path : paths) {
                File file = new File(path, targetCmd);
                if (file.exists() && file.isFile()) {
                    System.out.println(targetCmd + " is " + file.getAbsolutePath());
                    return;
                }
            }
        }

        System.out.println(targetCmd + ": not found");
    }

    /**
     * Handles the 'cd' built-in command.
     */
    private static void handleCd(List<String> args) {
        String targetPath;

        if (args.size() < 2 || args.get(1).equals("~")) {
            targetPath = System.getenv("HOME");
            if (targetPath == null) {
                targetPath = System.getProperty("user.home");
            }
        } else {
            targetPath = args.get(1);
        }

        File targetDir = new File(targetPath);
        if (!targetDir.isAbsolute()) {
            targetDir = new File(currentWorkingDirectory, targetPath);
        }

        if (targetDir.exists() && targetDir.isDirectory()) {
            try {
                currentWorkingDirectory = targetDir.getCanonicalPath();
            } catch (IOException e) {
                currentWorkingDirectory = targetDir.getAbsolutePath();
            }
        } else {
            System.out.println("cd: " + targetPath + ": No such file or directory");
        }
    }

    /**
     * Handles external executables found in PATH.
     */
    private static void handleExternalCommand(List<String> args) {
        String command = args.get(0);
        try {
            ProcessBuilder pb = new ProcessBuilder(args);
            pb.directory(new File(currentWorkingDirectory));
            pb.inheritIO(); 
            Process process = pb.start();
            process.waitFor();
        } catch (IOException e) {
            System.out.println(command + ": command not found");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Parses the command line string, respecting single quotes.
     */
    private static List<String> parseArguments(String cmdLine) {
        List<String> args = new ArrayList<>();
        StringBuilder currentArg = new StringBuilder();
        boolean inSingleQuotes = false;
        boolean hasContent = false;

        for (int i = 0; i < cmdLine.length(); i++) {
            char ch = cmdLine.charAt(i);

            if (inSingleQuotes) {
                if (ch == '\'') {
                    inSingleQuotes = false;
                    hasContent = true;
                } else {
                    currentArg.append(ch);
                }
            } else {
                if (ch == '\'') {
                    inSingleQuotes = true;
                } else if (Character.isWhitespace(ch)) {
                    if (currentArg.length() > 0 || hasContent) {
                        args.add(currentArg.toString());
                        currentArg.setLength(0);
                        hasContent = false;
                    }
                } else {
                    currentArg.append(ch);
                }
            }
        }

        if (currentArg.length() > 0 || hasContent) {
            args.add(currentArg.toString());
        }

        return args;
    }
}