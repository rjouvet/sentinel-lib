# Keep the full public API surface — applied automatically to integrators by R8
-keep public interface io.idnow.sentinel.SecurityEvaluatorContract { *; }
-keep public class io.idnow.sentinel.SecurityEvaluator { *; }
-keep public class io.idnow.sentinel.UISecurityHelper { *; }
-keep public class io.idnow.sentinel.NetworkSecurityHelper { *; }
-keep public class io.idnow.sentinel.SecurityConfig { *; }
-keep public class io.idnow.sentinel.SecurityPolicy { *; }
-keep public class io.idnow.sentinel.SecurityReport { *; }
-keep public enum io.idnow.sentinel.SecurityFlag { *; }
-keep public enum io.idnow.sentinel.RiskLevel { *; }
