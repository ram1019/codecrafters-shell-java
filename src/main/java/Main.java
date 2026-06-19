import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

public class Main {
    // Track the current working directory of our shell
    private static String currentWorkingDirectory = System.getProperty("user.dir");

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

            // Parse arguments (respecting single quotes)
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
            // 3. Built-in: cd (New Stage Logic)
            else if (command.equals("cd")) {
                handleCd(parsedArgs);
            } 
            // 4. External Commands (cat, ls, etc.)
            else {
                try {
                    ProcessBuilder pb = new ProcessBuilder(parsedArgs);
                    // Crucial: Set the working directory for the external process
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
        }
    }

    /**
     * Handles the 'cd' built-in command logic.
     */
    private static void handleCd(List<String> args) {
        String targetPath;

        // If no arguments or '~', navigate to the HOME directory
        if (args.size() <2 || args.get(1).equals("~")) {
            targetPath = System.getenv("HOME");
            if (targetPath == null) {
                targetPath = System.getProperty("user.home");
            }
        } else {
            targetPath = args.get(1);
        }

        File targetDir = new File(targetPath);
        
        // If it's a relative path, resolve it against our current tracking directory
        if (!targetDir.isAbsolute()) {
            targetDir = new File(currentWorkingDirectory, targetPath);
        }

        // Verify if the directory exists and is valid
        if (targetDir.exists() && targetDir.isDirectory()) {
            try {
                // Get Canonical Path to clean up any redundant '.' or '..' segments
                currentWorkingDirectory = targetDir.getCanonicalPath();
            } catch (IOException e) {
                currentWorkingDirectory = targetDir.getAbsolutePath();
            }
        } else {
            System.out.println("cd: " + targetPath + ": No such file or directory");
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