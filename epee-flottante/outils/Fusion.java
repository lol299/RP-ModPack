import java.util.*;import java.util.zip.*;import java.io.*;
public class Fusion{public static void main(String[] a)throws Exception{Set<String> v=new HashSet<>();
 try(ZipOutputStream o=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(a[0])))){for(int i=1;i<a.length;i++)try(ZipFile z=new ZipFile(a[i])){for(var e:Collections.list(z.entries()))if(e.getName().endsWith(".class")&&v.add(e.getName())){o.putNextEntry(new ZipEntry(e.getName()));z.getInputStream(e).transferTo(o);}}}}}
