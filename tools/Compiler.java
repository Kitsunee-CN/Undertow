import javax.tools.*;
import java.util.*;
public class Compiler {
 public static void main(String[] a) {
  JavaCompiler c=ToolProvider.getSystemJavaCompiler();
  var fm=c.getStandardFileManager(null,Locale.ENGLISH,java.nio.charset.StandardCharsets.UTF_8);
  var result=c.getTask(null,fm,null,List.of("-encoding","UTF-8","-proc:none","-classpath",a[0],"-d",a[1]),null,
   fm.getJavaFileObjectsFromStrings(Arrays.asList(a).subList(2,a.length))).call();
  System.exit(result?0:1);
 }
}