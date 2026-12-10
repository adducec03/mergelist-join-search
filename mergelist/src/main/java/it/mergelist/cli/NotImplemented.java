package it.mergelist.cli;

/** Shared behaviour of subcommands that are still skeletons. */
final class NotImplemented {

    /** Exit code returned by a skeleton subcommand. */
    static final int EXIT_CODE = 2;

    private NotImplemented() {
    }

    static int report(String command, String phase) {
        System.err.printf("Il comando '%s' non è ancora implementato (fase %s in docs/TASKS.md).%n", command, phase);
        return EXIT_CODE;
    }
}
