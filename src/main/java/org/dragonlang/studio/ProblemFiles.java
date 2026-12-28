package org.dragonlang.studio;

import com.intellij.openapi.util.Condition;
import com.intellij.openapi.vfs.VirtualFile;

/** Lets errors in .dgn files mark the file and its folders in the Project view. */
public final class ProblemFiles implements Condition<VirtualFile> {
    @Override
    public boolean value(VirtualFile file) {
        return "dgn".equals(file.getExtension());
    }
}
