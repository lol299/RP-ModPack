import net.minecraftforge.srgutils.*; import java.io.File; import java.nio.file.Path;
public class Cartes { public static void main(String[] a) throws Exception {
 IMappingFile srg=IMappingFile.load(new File(a[0])), moj=IMappingFile.load(new File(a[1]));
 // sens du fichier Mojang detecte automatiquement
 if(moj.getClass("net/minecraft/world/entity/Entity")==null || moj.getClass("net/minecraft/world/entity/Entity").getMapped().contains("/")) moj=moj.reverse();
 System.out.println(moj.remapClass("net/minecraft/world/entity/Entity"));
 IMappingFile m=moj.chain(srg);
 System.out.println(m.getClass("net/minecraft/world/entity/Entity").remapMethod("tick","()V")+" "+m.getClasses().size());
 m.write(Path.of(a[2]).toAbsolutePath(),IMappingFile.Format.TSRG2,false);
}}
