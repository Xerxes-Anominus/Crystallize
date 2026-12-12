package crystallize.util;

import mindustry.Vars;
import mindustry.ctype.Content;
import mindustry.ctype.ContentType;

public final class CrystContent {
    public static final String MOD_NAME = "crystallize";

    private CrystContent() {}
    
    @SuppressWarnings("unchecked")
    public static <T extends Content> T find(ContentType type, String name) {
        return find(type, name, null);
    }

    /**
     * Tìm content theo tên: tên đầy đủ -> thêm tiền tố "crystallize-" -> thêm tiền tố của mod nguồn
     * (dùng khi đọc file cấu hình của addon, để addon ghi tên ngắn không cần tiền tố mod của mình).
     */
    @SuppressWarnings("unchecked")
    public static <T extends Content> T find(ContentType type, String name, String sourceMod) {
        if(name == null || name.isBlank()) return null;
        name = name.trim();
        Content c = Vars.content.getByName(type, name);

        if(c == null) c = Vars.content.getByName(type, MOD_NAME + "-" + name);
        if(c == null && sourceMod != null && !sourceMod.equals(MOD_NAME)) c = Vars.content.getByName(type, sourceMod + "-" + name);

        return (T)c;
    }
}