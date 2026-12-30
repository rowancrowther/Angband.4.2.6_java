/*
 * Copyright (c) 1987-2022 Angband contributors.
 *
 * This work is free software; you can redistribute it and/or modify it
 * under the terms of either:
 *
 * a) the GNU General Public License as published by the Free Software
 *    Foundation, version 2, or
 *
 * b) the Angband licence:
 *    This software may be copied and distributed for educational, research,
 *    and not for profit purposes provided that this copyright and statement
 *    are included in all such copies.  Other copyrights may also apply.
 *
 *    Java code and ANTLR4 grammars copyright (c) Rowan Crowther 2026
 */

package uk.co.jackoftradesltd;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.VisibleForTesting;
import uk.co.jackoftradesltd.backend.io.AngDir;
import uk.co.jackoftradesltd.channel.*;
import uk.co.jackoftradesltd.channel.directories.AngbandDirs;
import uk.co.jackoftradesltd.channel.enums.CoreLifecycleEvent;
import uk.co.jackoftradesltd.channel.enums.UILifecycleEvent;
import uk.co.jackoftradesltd.channel.globals.Angband;
import uk.co.jackoftradesltd.channel.messages.CoreMessage;
import uk.co.jackoftradesltd.channel.messages.UIMessage;
import uk.co.jackoftradesltd.frontend.SwingUI;
import uk.co.jackoftradesltd.middle.game.gameengine.Core;
import uk.co.jackoftradesltd.middle.utils.quit.Quit;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * The entry point: parse the command line, then either answer it and stop, or build the two halves
 * of the game, start them, and wait for both to finish. This is the port of {@code main()}
 * ({@code [C] src/main.c}).
 *
 * <p>Where C's {@code main()} goes on to call {@code play_game()} and blocks there for the whole
 * session, this one blocks in {@link Thread#join()} instead - which is the same shape from a
 * distance and a different thing underneath. C is waiting for the game because it <em>is</em> the
 * game; this waits for two threads it owns and does no game work itself, holding neither channel
 * end after it has handed them out.
 *
 * <p><b>Waiting is the point, not politeness.</b> The last thing the core does before its thread
 * ends is answer the shutdown handshake, so a {@code main} that returned early would let the JVM
 * race the save. Joining both is what turns "the save finished before the process did" from a
 * hope into a guarantee on the ordinary path, where the program ends by running out of threads.
 *
 * <p><b>A quit or a crash is the exception.</b> It reaches a handler - the {@code catch} in
 * {@link #startSwingUI} for the UI half, the uncaught-exception handler in {@link #main} for the
 * core - and that handler posts its shutdown message and then calls {@link System#exit} itself,
 * with status 0 for a clean quit and -1 otherwise, without waiting for the other half. A
 * rejected {@code -d} also exits, with status -1, before any thread exists. The {@code debug}
 * flag switches off the two handler exits, which is what lets a test drive them.
 *
 * <p>This is also the only class that names both halves. {@link SwingUI} and {@link Core}
 * are imported here and nowhere across the boundary from each other; everything they say to one
 * another goes through the {@code channel} package.
 *
 * <p>Two kinds of argument, and the difference decides how the method ends. Most switches only
 * set a value and fall through to the launch at the bottom. {@code -l} and anything unrecognized
 * are questions rather than settings: they put their answer in a window and {@code return}, so
 * the game never starts. Those windows close the process themselves through
 * {@code EXIT_ON_CLOSE}, which is why returning is enough.
 *
 * <p>Class Main coded before 261015, commented in full on 261015, {@code -d} exit status corrected on 261203.
 *
 * @author Rowan Crowther
 */
public class Main {
    /**
     * Logger for the fatal lines the two crash handlers and the {@code -d} check write.
     *
     * <p>Field logger coded before 261015, commented in full on 261015.
     */
    private static final Logger logger = LogManager.getLogger();

    /**
     * When {@code true}, the UI half's {@code catch} and the core thread's uncaught-exception
     * handler skip their {@link System#exit} call and finish normally instead. It exists for
     * tests: a test that crashes either half would otherwise end the whole test JVM (status 255
     * under Gradle) and stop every test after it. {@code MainTest} sets it by reflection around
     * the crash-path tests and puts it back afterwards; nothing in {@code src/main} ever sets it.
     *
     * <p>The {@code -d} rejection in {@link #main} does not honour it and always exits.
     *
     * <p>Field debug coded on 261015, commented in full on 261015.
     */
    public static boolean debug = false;

    /**
     * The UI thread's body: build the front end, put its window up on the EDT, and then become the
     * loop that reads this half's inbox.
     *
     * <p><b>A method that returns a {@code Runnable}, not a {@code Runnable} itself.</b>
     * {@code run()} takes no arguments, so anything the body needs has to be state it carries; a
     * lambda built here carries it by capturing these three parameters. That is what let the
     * options stop being a static field read from the EDT and become an ordinary argument.
     *
     * <p><b>Two threads, and the {@code invokeAndWait} is the join between them.</b> Only the EDT may
     * touch realized Swing components, so {@link SwingUI#init()} is run on it - but
     * {@link SwingUI#startLoop()} blocks for the whole session, and blocking the EDT would freeze
     * the window it just built. So the bootstrap goes to the EDT and the loop stays here, on the
     * thread this runnable is given to.
     *
     * <p>The loop starts only when {@code init} has finished, so there is always a window to paint
     * into. The core does not wait for any of this. It starts loading as soon as its own thread
     * runs, and whatever it sends early stays on this half's inbox until the loop reads it. The wait
     * cannot deadlock, because {@code init} never waits for this thread.
     *
     * <p>Waiting is also what makes a failed {@code init} end the program. An exception on the EDT
     * comes back here as an {@link InvocationTargetException}. The inner {@code try} rethrows it as a
     * {@link RuntimeException}, which the outer {@code catch} handles; a {@code catch} beside that
     * one could not do it, because one {@code catch} never sees what another throws. The front end is
     * built inside the outer {@code try} for the same reason, so a machine with no display ends here
     * too. C's {@code main()} ({@code [C] src/main.c}) likewise quits when it cannot prepare a
     * display module.
     *
     * <p><b>The {@code catch} is this half's crash path, and it is a {@code catch} rather than an
     * {@link Thread.UncaughtExceptionHandler} for one plain reason: scope.</b> A handler installed
     * on the thread in {@code main} would have no front end to shut down - {@code swingUI} is a
     * local of this lambda, built after {@code main} has handed the work over. Catching here also
     * means the thread ends by returning rather than by throwing, so there is nothing left for a
     * handler to do. The core's half of the same problem has the opposite shape and so takes the
     * opposite answer; see {@link #main}.
     *
     * <p>A dead or quitting UI half owes two things, and the {@code catch} and the {@code finally}
     * cover one each. {@code SAVE_AND_STOP}, sent from the {@code catch}, is what unparks the core,
     * which would otherwise sit in {@code receive()} forever waiting for a front end that no longer
     * exists; nothing waits for the {@code STOPPED} that comes back, and it simply rests unread on
     * an inbox whose reader has gone. Disposing the windows, queued from the {@code finally}, is the
     * other: the EDT is kept alive by displayable windows, so until they go the JVM outlives both
     * halves - a running program with nothing running in it.
     *
     * <p>The {@code catch} also tells a clean quit from everything else. {@code Quit} throws a
     * {@code GameQuitException} with no message for a clean quit, and only that logs nothing and
     * means exit status 0. A {@code GameQuitException} with a message, or any other exception with or
     * without one, is logged at fatal as {@code angband-ui died.} and means -1. Unless {@code debug} is set, the {@code catch} then
     * calls {@link System#exit} straight after sending, so the JVM ends there and the
     * {@code finally}'s disposal is never reached - the windows go with the process. With
     * {@code debug} set, as {@code MainTest} does, the {@code catch} falls through to the
     * {@code finally} and the thread ends by returning.
     *
     * <p>The disposal is in a {@code finally} because it is owed on the clean path too, where
     * {@code startLoop()} returns normally after {@code UILoop} has already queued a
     * {@code closeDown} of its own. Two disposals are harmless - {@code dispose()} on a disposed
     * window does nothing, which {@code SwingUITest.closeDownIsSafeToRepeat} pins - and a missing
     * one hangs the program, so the duplicate is the right way to be wrong.
     *
     * <p>Two limits worth knowing before they bite. Only {@link RuntimeException} is caught, so an
     * {@link Error} - {@code OutOfMemoryError}, a stack overflow - still leaves by the default
     * handler and still hangs; that is a considered line rather than an oversight, since a JVM in
     * that state cannot be relied on to send anything. One thrown inside {@code init} is covered,
     * because it arrives wrapped like any other failure there. And on the paths that do reach the
     * {@code finally}, the disposal only releases the EDT if <em>every</em> displayable window
     * goes: {@link SwingUI#closeDown()} walks the front end's own list, which today holds the
     * single game window, but the {@code -l} and usage frames built by {@link #displayText} are
     * not in it and neither would a dialog be.
     *
     * <p>Function startSwingUI coded before 261015, commented in full on 261015, updated on 261230
     * to wait for {@code init} and to recognize a clean quit by its type.
     *
     * @param uiChannel     the UI thread's pair of ends - its inbox, and its way of reaching the
     *                       core
     * @param edtChannel     the send-only end the window listener posts close requests on
     * @param startupOptions the parsed command line
     * @return the body for the {@code angband-ui} thread
     */
    private static Runnable startSwingUI(UIChannel uiChannel, EDTChannel edtChannel,
                                         StartupOptions startupOptions) {
        return () -> {
            SwingUI swingUI = null;
            try {
                swingUI = new SwingUI(uiChannel, edtChannel, startupOptions);
                try {
                    SwingUtilities.invokeAndWait(swingUI::init);
                } catch (InterruptedException | InvocationTargetException e) {
                    throw new RuntimeException(e);
                }
                swingUI.startLoop();
            } catch (RuntimeException e) {
                boolean success = (e.getMessage() == null && e instanceof Quit.GameQuitException);
                
                if (!success)
                    logger.fatal("angband-ui died.", e);
                
                uiChannel.uiSender().send(new UIMessage.LifecycleUIMessage(UILifecycleEvent.SAVE_AND_STOP));
                
                if (!debug)
                    System.exit(success ? 0 : -1);
            } finally {
                if (swingUI != null)
                    SwingUtilities.invokeLater(swingUI::closeDown);
            }
        };
    }

    /**
     * The core thread's body: build the core and hand it the thread for the rest of the session.
     *
     * <p>The core's set-up lives inside {@link Core#gameLoop()}, so there is no ordering here for
     * a caller to get wrong - which is the difference between this lambda and the UI's. That
     * one coordinates two objects and an EDT hop; this one just names where the core's thread
     * begins.
     *
     * <p>C has no counterpart: its {@code main()} runs {@code init_angband()} and
     * {@code play_game()} on the one thread it has. Anything this thread throws reaches the
     * uncaught-exception handler {@link #main} installs before starting it.
     *
     * <p>Function startCore coded before 261203, commented in full on 261203.
     *
     * @param coreChannel    the core's pair of ends - its inbox, and its way of reaching the UI
     * @param startupOptions the parsed command line
     * @return the body for the {@code angband-core} thread
     */
    private static Runnable startCore(CoreChannel coreChannel, StartupOptions startupOptions) {
        return () -> {
            Core core = new Core(coreChannel, startupOptions);
            core.gameLoop();
        };
    }
    
    /**
     * Parse {@code args}, then start both halves and wait for them - unless an argument asked a
     * question instead, in which case the answer is displayed and this returns without starting
     * anything.
     *
     * <p><b>The last dozen lines are the whole of the port's start-up wiring.</b> One
     * {@link Channels} set is created, which is the only place the two queues come into existence
     * and the only way a sender and its matching receiver can be guaranteed to be looking at the
     * same one. Each half is then given exactly the ends it is entitled to and nothing more - the
     * UI gets both of its own plus the EDT's send-only view, the core gets its pair - and after
     * that neither can reach the other except by sending.
     *
     * <p>Both threads are named, which costs nothing and is worth it the first time a stack trace
     * or a thread dump has to be read: {@code angband-ui} and {@code angband-core} say which half
     * is stuck without anyone having to work it out from the frames.
     *
     * <p><b>The handler is the crash path, and it exists because the handshake cannot cover its own
     * failure.</b> The shutdown is an exchange - the core answers {@code SAVE_AND_STOP} with
     * {@code STOPPED} - and a half that dies by exception never gets to take its turn, leaving the
     * other half parked on a queue nothing will ever arrive on. So the core's handler sends the
     * {@code STOPPED} its thread did not live to send, and a crash leaves by the shutdown path that
     * already exists rather than by a second one written for the purpose.
     *
     * <p>The handler covers a quit as well as a crash: a {@code GameQuitException} thrown on the
     * core thread arrives here like any other exception. One with no message is a clean quit,
     * logged as nothing and exiting with status 0; one with a message, or any other exception, is
     * logged at fatal as {@code angband-core died.} and exits with -1. Unless {@code debug} is set, the handler
     * calls {@link System#exit} straight after posting {@code STOPPED}, so nothing waits for the
     * UI half to answer.
     *
     * <p>It is installed <em>before</em> {@link Thread#start()}, which is the whole reason those
     * two lines are separated. A handler set afterwards is a race: a thread that dies in its first
     * instruction dies before its handler exists, and the default handler prints to
     * {@code System.err} instead.
     *
     * <p><b>Only the core is handled here, and the asymmetry is deliberate.</b> The UI half needs
     * to dispose its windows as well as unpark its opposite number, and the front end it must
     * dispose is a local inside {@link #startSwingUI}'s lambda that this method never sees - so
     * that half is caught where it can be acted on, which is also why its thread does not throw -
     * it exits from the {@code catch}, or returns when {@code debug} is set. Neither shape is the
     * "right" one: each is where the thing that needs shutting down happens to be in scope.
     *
     * <p>What no handler here can do is rescue the EDT. It is not a thread this method started, so
     * it cannot be named, joined or handled; it ends only when the last displayable window is
     * disposed. The {@link System#exit} in each handler sidesteps that, so the EDT does not hold the
     * JVM open on those paths. Where the exit is skipped ({@code debug}), or the failure is an
     * {@link Error} the {@code catch} does not cover, the UI half's disposal is what ends the
     * process, and a crash that skipped it would hang the JVM around a dead program.
     *
     * <p>The order of the two {@code join} calls does not matter. Neither thread can finish before
     * the other has played its part in the handshake, so whichever is waited on first, the second
     * has either already ended or is about to.
     *
     * <p>An interrupt while joining is logged and returns, which leaves the two threads running
     * with nobody waiting for them - the program would then end whenever they do, without the
     * guarantee the joins exist to provide. Nothing interrupts this thread today, so it is a
     * recorded gap rather than a live one.
     *
     * <p>The loop rewrites anything that is not a switch (too short, or not starting with
     * {@code -}) to {@code "-h"} so it falls into {@code default} and prints the usage, which is
     * how C's {@code main()} treats a stray word too.
     *
     * <p>Trailing text after a switch letter follows C's single {@code if (*arg) goto usage} after
     * its {@code switch}: {@code -c}, {@code -n}, {@code -w} and {@code -g} accept nothing after
     * the letter, so {@code -cx} and {@code -g3} reach usage. C's {@code -g3} does run its
     * {@code atoi} first, but still ends in usage. {@code -l} never reaches that check in C (it
     * exits from inside the {@code switch}), so {@code -lfoo} lists as {@code -l} does, here too.
     * {@code -u} and {@code -d} take the rest of the argument as their value.
     *
     * <p>Outstanding: {@code -m}, {@code -s}, {@code -f} and {@code --} have no case and reach
     * usage, where C accepts all four ({@code -s} only in a {@code SOUND} build).
     *
     * <p>{@code -d} is applied here rather than being carried in {@link StartupOptions}, because
     * a directory override has to be in force before anything opens a file under it - the same
     * reason C rewrites its {@code ANGBAND_DIR_*} buffers before {@code init_angband()}. Each one
     * goes through {@link #checkDirectoryOption} before it is applied: it must split into a name
     * and a path, the path must not be empty, and the name must be a known directory; a path that
     * does not exist yet is then created, as C's {@code change_path()} does, and only a failed
     * create refuses it. A rejected one logs the message at fatal, prints it to
     * {@code System.err} and exits with status -1, before any thread has been created.
     *
     * <p>Function main coded before 261015, commented in full on 261203, updated on 261230 to recognize
     * a clean quit by its type.
     *
     * @param args the raw command line
     */
    public static void main(String[] args) {
        // Declare the start option defaults
        boolean selectSavefile = false;
        boolean startNewCharacter = false;
        boolean resurrectDeadCharacter = false;
        boolean requestGraphicsMode = false;
        String useSpecificCharacter = System.getProperty("user.name");
        if (useSpecificCharacter == null || useSpecificCharacter.isEmpty()) {
            useSpecificCharacter = "PLAYER";
        }

        for (String arg : args) {
            if (arg.length() < 2 || arg.charAt(0) != '-') arg = "-h";
            switch (arg.charAt(1)) {
                case 'c' -> {
                    if (arg.length() != 2) {
                        printUsage();
                        return;
                    }
                    selectSavefile = true;
                }
                case 'n' -> {
                    if (arg.length() != 2) {
                        printUsage();
                        return;
                    }
                    startNewCharacter = true;
                }
                case 'l' -> {
                    listSaves();
                    return;
                }
                case 'w' -> {
                    if (arg.length() != 2) {
                        printUsage();
                        return;
                    }
                    resurrectDeadCharacter = true;
                }
                case 'g' -> {
                    if (arg.length() != 2) {
                        printUsage();
                        return;
                    }
                    requestGraphicsMode = true;
                }
                case 'u' -> {
                    useSpecificCharacter = arg.substring(2);
                    if (useSpecificCharacter.isEmpty()) {
                        printUsage();
                        return;
                    }
                }
                case 'd' -> {
                    String error = checkDirectoryOption(arg);
                    if (error != null) {
                        logger.fatal(error);
                        System.err.println(error);
                        System.exit(-1);
                    }
                    String[] dirs = arg.substring(2).split("=", 2);
                    String dir = dirs[1];
                    // Every ANGBAND_DIRS path ends in a separator, as the defaults do, because
                    // callers join file names straight onto it.
                    if (dir.charAt(dir.length() - 1) != File.separatorChar)
                        dir = dir + File.separator;
                    AngbandDirs.setDirectory(dirs[0], dir);
                }

                // For future development Modules (if needed) and Sound.

                default -> {
                    printUsage();
                    return;
                }
            }
        }

        StartupOptions options = new StartupOptions(selectSavefile, startNewCharacter,
                resurrectDeadCharacter, requestGraphicsMode, useSpecificCharacter,
                "", new ArrayList<>());

        Channels channels = Channels.create();

        Thread uiThread = new Thread(startSwingUI(channels.uiChannel(), channels.edtChannel(), options), "angband-ui");
        Thread coreThread = new Thread(startCore(channels.coreChannel(), options), "angband-core");

        coreThread.setUncaughtExceptionHandler((t, e) -> {
            boolean success = (e.getMessage() == null && e instanceof Quit.GameQuitException);
            if (!success)
                logger.fatal("{} died.", t.getName(), e);
            channels.coreChannel().coreSender().send(new CoreMessage.LifecycleCoreMessage(CoreLifecycleEvent.STOPPED));
            if (!debug) System.exit(success ? 0 : -1);
        });

        // The UIThread catch of a dead thread without a closedown message is in startSwingUI. 

        uiThread.start();
        coreThread.start();

        try {
            uiThread.join();
            coreThread.join();
        } catch (InterruptedException e) {
            logger.error("Unable to join threads", e);
        }
    }

    /**
     * Validate a {@code -d<dir>=<path>} argument and make its target directory ready - the port
     * of C's {@code change_path()} ({@code [C] src/main.c}). Returns {@code null} on success; any
     * other value is a message the caller should report and exit on.
     *
     * <p>Three checks run in order, each ending the method the moment it fails: {@code arg} must
     * split into exactly a name and a path, the path half must not be empty, and the name half
     * must be one {@link AngbandDirs.ANGBAND_DIRS} already knows - matched case-insensitively,
     * the same as C's {@code my_stricmp} comparison in {@code change_path()}
     * ({@code [C] src/z-util.c}), so {@code -dSAVE=...} is accepted and {@code -dSAVEE=...} is
     * not. Only once all three pass does this create {@code path} if it is not already there,
     * mirroring C's {@code dir_create(dirpath)} - which also creates rather than requires, so a
     * merely-missing path is not a failure.
     *
     * <p>Reports by returning a string rather than throwing or exiting itself, so
     * {@link #main(String[])} decides how the error is surfaced; that separation is also what
     * makes the three rejection branches reachable by test, which {@code MainTest} depends on -
     * the check used to live inline in {@code main} and would otherwise take the test worker down
     * with it via {@code System.exit}.
     *
     * <p>Splits on the first {@code =} only, where C's {@code strtok(info_copy, "=")} skips
     * leading and repeated {@code =} and stops the path at the next one. The path half is
     * accepted as it is (see {@code docs/Accepted_Deviations.md}, "Main"). Outstanding (parked
     * 261203): {@code -d=save=/tmp} is refused here because the name half comes out empty, where C
     * reads it as {@code save}. A leading {@code ~} in the path is not expanded, where C's
     * {@code path_build()} ({@code z-file.c}) expands it to the home directory.
     *
     * <p>Function checkDirectoryOption coded on 260914, commented in full on 261203.
     *
     * @param arg the raw {@code -d<dir>=<path>} argument, unsplit
     * @return {@code null} on success, or a message describing what is wrong with {@code arg}
     */
    @VisibleForTesting
    static String checkDirectoryOption(String arg) {
        String[] dirs = arg.substring(2).split("=", 2);
        if (dirs.length != 2)
            return "Error: invalid directory path '" + arg + "'. Should be '-d<dir>=<path>'.";
        if (dirs[1].isEmpty())
            return "Error: empty directory path, expected '-d<dir>=<path>', received '-d<dir>='";
        try {
            if (!AngbandDirs.ANGBAND_DIRS.contains(dirs[0])) {
                return "Error: unrecognized -d parameter: " + dirs[0];
            }
            String dir = dirs[1];
            Path dirPath = Paths.get(dir);
            if (!dirPath.toFile().isDirectory()) {
                // Create the new directory
                Files.createDirectories(dirPath);
            }
            // No errors - return null to signal this, as opposed to an empty string which would signal an error
            return null;
        } catch (Exception e) {
            return "Error: failure to create '" + dirs[0] + "' directory: " + dirs[1] + ": " + e.getMessage();
        }
    }

    /**
     * Show the {@code -} switches and stop being useful - the port of C's {@code usage()}
     * ({@code [C] src/main.c}), where the text is printed inline at the {@code usage:} label in
     * {@code main()} rather than from a function of its own. Reached by {@code -h}, by any
     * unknown switch, by any argument that is not a switch at all, by {@code -c}, {@code -n},
     * {@code -w} or {@code -g} with text after the letter, and by a {@code -u} with no name
     * after it.
     *
     * <p>The directory lines are generated from {@code ANGBAND_DIRS} rather than typed out, so a
     * new directory appears in the usage text by existing. They print the paths <em>live</em>, so
     * an earlier {@code -d} on the same command line is reflected in what is shown.
     *
     * <p>The sound and module lines are commented out because neither option is parsed yet;
     * they are left in place as the shape of what C prints there. C prints its {@code -m} line
     * in every build; here it is among the commented-out lines.
     *
     * <p>C quits with {@code quit(NULL)}, status 0, straight after printing. Here the window's
     * {@code EXIT_ON_CLOSE} ends the process with status 0 when it is closed.
     *
     * <p>Function printUsage coded before 261203, commented in full on 261203.
     */
    private static void printUsage() {
        List<String> output = new ArrayList<>();
        output.add("Usage: angband [options] [-- subopts]");
        output.add("  -c             Select savefile with a menu; overrides -n");
        output.add("  -n             Start a new character (WARNING: overwrites default savefile without -u)");
        output.add("  -l             Lists all savefiles you can play");
        output.add("  -w             Resurrect dead character (marks savefile)");
        output.add("  -g             Request graphics mode");
        output.add("  -u<who>        Use your <who> savefile");
        output.add("  -d<dir>=<path> Override a specific directory with <path>. <path> can be:");

        for (AngbandDirs.ANGBAND_DIRS dir : AngbandDirs.ANGBAND_DIRS.values()) {
            output.add(String.format("    %s (default is %s)", dir.getName(), dir.getPath()));
        }

        output.add("                 Multiple -d options are allowed.");
        /*
              System.out.println("  -s<mod>        Use sound module <sys>:");
              printSoundHelp();
              System.out.println("  -m<sys>        Use module <sys>, where <sys> can be:");
        */

        displayText(output, false);
    }

    /**
     * List the savefiles the player could load - the {@code -l} switch. Reads the save directory
     * through {@link AngDir}, which yields plain files one at a time and skips sub-directories,
     * and shows the names in a window. If the directory cannot be opened at all, it passes
     * {@code null} to {@link #displayText}, which shows {@code "Cannot open savefile directory."}
     * instead - the message C's {@code list_saves()} ({@code main.c}) quits with.
     *
     * <p>Asks {@code ANGBAND_DIRS.SAVE} for its path rather than reading a constant, so a
     * {@code -d} earlier on the same command line is honoured.
     *
     * <p>C returns to {@code main()}, which calls {@code exit(0)}; here the window's
     * {@code EXIT_ON_CLOSE} does the same job.
     *
     * <p>Outstanding (parked 261203): C walks the directory with {@code got_savefile()}
     * ({@code ui-game.c}) and prints each entry as {@code " %-15s  %s"}: a leading space, the name
     * padded to 15, and the description {@code savefile_get_description()} reads from the file.
     * This reads through {@link AngDir} rather than the ported {@code SavefileGetterImpl} and shows
     * bare names. It waits on {@code get_savefile_details()}. Also parked: when the directory
     * cannot be opened this exits 0, where C's {@code quit_fmt} is a failure exit.
     *
     * <p>Function listSaves coded before 261203, commented in full on 261203.
     */
    private static void listSaves() {
        List<String> saves = new ArrayList<>();

        AngDir saveDirectory = AngDir.angDirFactory(AngbandDirs.ANGBAND_DIRS.SAVE.getPath());
        if (saveDirectory == null) {
            displayText(null, true);
            return;
        }

        String nextFile = saveDirectory.read();
        while (!nextFile.isEmpty()) {
            // TODO: Change this to put in the name and the description of the file. Currently parked
            saves.add(nextFile);
            nextFile = saveDirectory.read();
        }

        displayText(saves, true);
    }

    /**
     * Put one line per entry in a scrollable, read-only, monospaced window and show it. The
     * shared back end of {@link #printUsage()} and {@link #listSaves()} - the port's stand-in for
     * C printing to the terminal, which is not available once the game owns the display.
     *
     * <p>Monospaced and unwrapped because the usage text is column-aligned and would be nonsense
     * reflowed; both scrollbars appear as needed so long directory paths stay readable.
     *
     * <p>{@code isSaves} switches on the framing C prints around the list itself in
     * {@code list_saves()} ({@code [C] src/main.c}) - a {@code "Savefiles you can use are:"}
     * header and a {@code "Use angband -u<name>..."} footer around a non-empty list, or
     * {@code "There are no savefiles you can use."} alone when {@code messages} is empty. A
     * {@code null} {@code messages} means the save directory could not be opened, and shows
     * {@code "Cannot open savefile directory."} alone, the text C's {@code list_saves()} quits
     * with. {@link #printUsage()} passes {@code false}, since C's {@code usage()} never prints any of
     * that text; {@link #listSaves()} passes {@code true}.
     *
     * <p>{@code EXIT_ON_CLOSE} is doing real work here, not just tidying up. Both callers
     * {@code return} straight after this, so nothing else will ever end the process: closing this
     * window <em>is</em> how the program terminates. A close operation that merely hides the
     * window would leave the JVM alive on the EDT with nothing on screen.
     *
     * <p>Built on the calling thread rather than the EDT, which is against Swing's usual rule.
     * It is the benign case: this is only reached on paths that never start the front end, so no
     * other thread ever touches these components, and nothing here is read again after
     * {@code setVisible}.
     *
     * <p>Each entry is written exactly as given, followed by a newline. Any column layout is the
     * caller's job, as C's {@code printf} formats are.
     *
     * <p>Function displayText coded on 260914, commented in full on 261203.
     *
     * @param messages the lines to show, in order; {@code null} only from {@link #listSaves()},
     *                 when the save directory could not be opened
     * @param isSaves  {@code true} to frame {@code messages} as a savefile list, per C's
     *                 {@code list_saves()}; {@code false} to show them exactly as given, per C's
     *                 {@code usage()}
     */
    private static void displayText(List<String> messages, boolean isSaves) {
        OutputWindow window = new OutputWindow();

        // create the window state
        window.setTitle(Angband.buildId + " - initial details");
        window.setSize(800, 600);
        window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        JTextArea textArea = new JTextArea();
        textArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        JScrollPane scrollPane = new JScrollPane(textArea,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        textArea.setEditable(false);
        textArea.setLineWrap(false);
        StringBuilder text = new StringBuilder();
        String before = "";
        String after = "";
        if (isSaves) {
            if (messages == null) {
                before = "Cannot open savefile directory.\n";
                after = "";
            } else if (messages.isEmpty()) {
                before = "There are no savefiles you can use.\n";
                after = "";
            } else {
                before = "Savefiles you can use are:\n";
                after = "\nUse angband -u<name> to use savefile <name>.";
            }
        }
        text.append(before);
        if (messages != null) {
            for (String message : messages) {
                text.append(message).append("\n");
            }
        }
        text.append(after);
        textArea.setText(text.toString());
        window.setContentPane(scrollPane);
        window.setLocationRelativeTo(null);
        window.setVisible(true);
    }

    /**
     * The frame {@link #displayText} fills. A bare {@link JFrame} subclass that adds nothing yet;
     * it exists to give these pre-game windows a name of their own, separate from the game window
     * {@code SwingUI} builds.
     *
     * <p>Java-only: C has no counterpart. Its {@code usage()} and {@code list_saves()} ({@code main.c})
     * print to the terminal, and this frame, filled by {@link #displayText}, is the port's stand-in
     * for that. It has no fields, methods or constructor of its own, so a plain {@link JFrame}
     * would behave identically; everything about the window is set from outside by
     * {@link #displayText}.
     *
     * <p>Class OutputWindow coded before 261014, commented in full on 261015.
     *
     * @author Rowan Crowther
     */
    private static class OutputWindow extends JFrame {

    }
}