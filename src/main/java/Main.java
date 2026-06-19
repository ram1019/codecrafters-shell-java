import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class Main {
    public static void main(String[] args) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));

        while (true) {
            System.out.print("$ ");
            String input = reader.readLine();

            if (input == null) {
                break; // EOF (Ctrl+D)
            }

            input = input.trim();
            if (input.isEmpty()) {
                continue;
            }

            // Parse arguments manually to handle single quotes properly
            List<String> parsedArgs = parseArguments(input);
            if (parsedArgs.isEmpty()) {
                continue;
            }

            String command = parsedArgs.get(0);

            // Handle built-in commands
            if (command.equals("exit")) {
                System.exit(0);
            } else if (command.equals("echo")) {
                // Print arguments joined by a single space
                List<String> echoArgs = parsedArgs.subList(1, parsedArgs.size());
                System.out.println(String.join(" ", echoArgs));
            } else {
                // Handle external commands (like cat, ls, etc.)
                try {
                    ProcessBuilder pb = new ProcessBuilder(parsedArgs);
                    pb.inheritIO(); // Spawns the process using our terminal's stdin/stdout/stderr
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
     * Parses the command line string, respecting single quotes,
     * preserving spaces inside quotes, and concatenating adjacent strings.
     */
    private static List<String> parseArguments(String cmdLine) {
        List<String> args = new ArrayList<>();
        StringBuilder currentArg = new StringBuilder();
        boolean inSingleQuotes = false;
        boolean hasContent = false; // Ensures empty quotes '' register if isolated

        for (int i = 0; i < cmdLine.length(); i++) {
            char ch = cmdLine.charAt(i);

            if (inSingleQuotes) {
                if (ch == '\'') {
                    inSingleQuotes = false;
                    hasContent = true; // Mark that we've encountered a token component
                } else {
                    currentArg.append(ch);
                }
            } else {
                if (ch == '\'') {
                    inSingleQuotes = true;
                } else if (Character.isWhitespace(ch)) {
                    if (currentArg.length() > 0 || hasContent) {
                        args.add(currentArg.toString());
                        currentArg.setLength(0); // Clear the builder
                        hasContent = false;
                    }
                } else {
                    currentArg.append(ch);
                }
            }
        }

        // Add the final argument if one is pending
        if (currentArg.length() > 0 || hasContent) {
            args.add(currentArg.toString());
        }

        return args;
    }
}