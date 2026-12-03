// Checks that loose scripts under mod/data (such as mission definitions) compile the way the game
// compiles them. Compile and run it with the game's janino.jar and starfarer.api.jar on the classpath:
//   java -cp "<install>/starsector-core/*;tools" JaninoCheck mod data.missions.tdso_citadel_trial.MissionDefinition
import java.io.File;

/** Load loose mod scripts the way the game does: Janino's JavaSourceClassLoader. */
public class JaninoCheck {
    public static void main(String[] args) throws Exception {
        File srcRoot = new File(args[0]);   // the mod folder (scripts live under data/...)
        ClassLoader parent = JaninoCheck.class.getClassLoader();
        org.codehaus.janino.JavaSourceClassLoader cl =
                new org.codehaus.janino.JavaSourceClassLoader(parent, new File[] { srcRoot }, "UTF-8");
        int fail = 0;
        for (int i = 1; i < args.length; i++) {
            try {
                Class<?> c = cl.loadClass(args[i]);
                System.out.println("janino ok: " + c.getName());
            } catch (Throwable t) {
                fail++;
                System.out.println("JANINO FAIL: " + args[i] + " -> " + t);
                Throwable cause = t.getCause();
                while (cause != null) { System.out.println("   caused by: " + cause); cause = cause.getCause(); }
            }
        }
        System.exit(fail == 0 ? 0 : 1);
    }
}
