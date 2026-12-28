package org.dragonlang.studio;

import com.intellij.codeInsight.completion.CompletionContributor;
import com.intellij.codeInsight.completion.CompletionParameters;
import com.intellij.codeInsight.completion.CompletionResultSet;
import com.intellij.codeInsight.completion.PrioritizedLookupElement;
import com.intellij.codeInsight.lookup.LookupElement;
import com.intellij.codeInsight.lookup.LookupElementBuilder;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiElement;
import com.intellij.psi.tree.IElementType;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dragonlang.studio.core.Imports;
import org.dragonlang.studio.core.Language;
import org.dragonlang.studio.core.Scan;
import org.dragonlang.studio.core.Scope;
import org.dragonlang.studio.core.Symbols;
import org.jetbrains.annotations.NotNull;

public final class DragonCompletion extends CompletionContributor {
    @Override
    public void fillCompletionVariants(@NotNull CompletionParameters parameters, @NotNull CompletionResultSet result) {
        VirtualFile file = parameters.getOriginalFile().getVirtualFile();
        if (file == null || !file.isInLocalFileSystem()) return;
        CharSequence text = parameters.getEditor().getDocument().getCharsSequence();
        int at = parameters.getOffset();
        Imports.Spot spot = Imports.spot(text, at);
        if (spot != null) {
            imports(Path.of(file.getPath()), spot, text.subSequence(spot.start(), at).toString(), result);
            return;
        }
        PsiElement place = parameters.getPosition();
        IElementType kind = place.getNode() == null ? null : place.getNode().getElementType();
        boolean plain = kind == DragonTokens.of(Scan.Kind.STRING) && !place.getText().startsWith("`");
        if (plain || kind == DragonTokens.of(Scan.Kind.COMMENT)) return;
        while (at > 0 && Character.isJavaIdentifierPart(text.charAt(at - 1))) at--;
        String source = text.toString();
        List<DragonSdk.Declaration> declarations = DragonSdk.declarations(DragonSdk.appDir(Path.of(file.getPath()).getParent()));
        if (at > 0 && text.charAt(at - 1) == '.') members(source, at - 1, declarations, result);
        else names(source, at, declarations, result);
    }

    private static void names(String source, int at, List<DragonSdk.Declaration> declarations, CompletionResultSet result) {
        boolean type = Scope.wantsType(source, at);
        if (type) {
            for (Language.Entry e : Language.types()) result.addElement(first(LookupElementBuilder.create(e.name()).bold().withTypeText(e.about(), true)));
        } else {
            for (Scope.Name name : Scope.at(source, at).names()) {
                result.addElement(first(LookupElementBuilder.create(name.name()).withTypeText(name.kind(), true)
                    .withIcon(name.kind().equals("parameter") ? AllIcons.Nodes.Parameter : AllIcons.Nodes.Variable)));
            }
            for (String module : Scope.imports(source).keySet()) {
                result.addElement(LookupElementBuilder.create(module).withTypeText("module", true).withIcon(AllIcons.Nodes.Module));
            }
            for (String word : Scan.KEYWORDS) result.addElement(LookupElementBuilder.create(word).bold());
            for (Language.Entry e : Language.functions()) result.addElement(item(e, "built-in"));
        }
        Set<String> here = new HashSet<>();
        for (Symbols.Symbol s : Symbols.of(source)) {
            if (s.kind().equals("method") || type && !s.kind().equals("class")) continue;
            if (here.add(s.name())) result.addElement(item(s, "this file"));
        }
        for (DragonSdk.Declaration declaration : declarations) {
            Symbols.Symbol s = declaration.symbol();
            if (s.kind().equals("method") || type && !s.kind().equals("class") || s.name().startsWith("x_") || here.contains(s.name())) continue;
            result.addElement(item(s, declaration.file().getFileName().toString()));
        }
    }

    /** What may follow the dot at `dot`. */
    private static void members(String source, int dot, List<DragonSdk.Declaration> declarations, CompletionResultSet result) {
        int begin = dot;
        while (begin > 0 && Character.isJavaIdentifierPart(source.charAt(begin - 1))) begin--;
        String owner = source.substring(begin, dot);
        boolean chained = begin > 0 && source.charAt(begin - 1) == '.';
        Scope.Place place = Scope.at(source, begin);
        String type = "";
        if (!chained && !owner.isEmpty()) {
            Scope.Name known = place.names().stream().filter(n -> n.name().equals(owner)).findFirst().orElse(null);
            List<Language.Entry> module = known != null ? List.of() : Language.module(Scope.imports(source).getOrDefault(owner, ""));
            if (!module.isEmpty()) {
                for (Language.Entry e : module) result.addElement(item(e, owner));
                return;
            }
            type = owner.equals("this") || owner.equals("super") ? place.owner()
                : known != null ? known.type() : Character.isUpperCase(owner.charAt(0)) ? owner : "";
        } else if (owner.isEmpty() && dot > 0 && "\"'`".indexOf(source.charAt(dot - 1)) >= 0) {
            type = "text";
        }
        List<Language.Entry> own = Language.methods(type.isEmpty() || Character.isUpperCase(type.charAt(0)) ? "" : type);
        if (!own.isEmpty()) {
            for (Language.Entry e : own) result.addElement(item(e, type));
            return;
        }
        Map<String, Scope.Fields> classes = Scope.classes(source);
        Set<String> family = type.isEmpty() ? Set.of() : Scope.family(type, classes);
        // a class of another file, or one that extends such a class, can do more than is visible here
        boolean only = !family.isEmpty() && (type.equals(owner) || classes.keySet().containsAll(family));
        for (String name : family) {
            if (!classes.containsKey(name)) continue;
            for (Scope.Name field : classes.get(name).fields()) {
                result.addElement(first(LookupElementBuilder.create(field.name()).withTypeText(name, true).withIcon(AllIcons.Nodes.Field)));
            }
        }
        Set<String> here = new HashSet<>();
        for (Symbols.Symbol s : Symbols.of(source)) {
            if (s.kind().equals("method") && (!only || family.contains(s.owner())) && here.add(s.name())) result.addElement(item(s, s.owner()));
        }
        for (DragonSdk.Declaration declaration : declarations) {
            Symbols.Symbol s = declaration.symbol();
            if (!s.kind().equals("method") || s.name().startsWith("x_") || only && !family.contains(s.owner())) continue;
            if (only && here.contains(s.name())) continue;
            LookupElementBuilder item = item(s, s.owner());
            result.addElement(family.contains(s.owner()) ? first(item) : item);
        }
        if (!family.isEmpty()) return;
        // nothing is known about the value, so offer what texts, lists and maps can do
        for (String kind : List.of("text", "list", "map")) {
            for (Language.Entry e : Language.methods(kind)) result.addElement(item(e, kind));
        }
    }

    private static LookupElement first(LookupElementBuilder item) {
        return PrioritizedLookupElement.withPriority(item, 100);
    }

    private static LookupElementBuilder item(Language.Entry e, String from) {
        LookupElementBuilder item = LookupElementBuilder.create(e.name()).withTypeText(from, true)
            .withIcon(e.params() == null ? AllIcons.Nodes.Constant : AllIcons.Nodes.Function);
        return item.withTailText((e.params() == null ? "" : "(" + e.params() + ")") + "  " + e.about(), true);
    }

    private static LookupElementBuilder item(Symbols.Symbol s, String from) {
        LookupElementBuilder item = LookupElementBuilder.create(s.name()).withTypeText(from, true)
            .withIcon(s.kind().equals("class") ? AllIcons.Nodes.Class : s.kind().equals("value") ? AllIcons.Nodes.Constant : AllIcons.Nodes.Method);
        return s.kind().equals("value") ? item : item.withTailText("(" + (s.params() == null ? "" : s.params()) + ")", true);
    }

    private static void imports(Path file, Imports.Spot spot, String typed, CompletionResultSet result) {
        // names contain "/" and ":", which the usual prefix would stop at
        CompletionResultSet names = result.withPrefixMatcher(typed);
        int order = 0;
        for (Imports.Option option : Imports.options(DragonSdk.appDir(file.getParent()), DragonSdk.support(), file)) {
            LookupElementBuilder item = LookupElementBuilder.create(option.path())
                .withTypeText(option.group(), true)
                .withIcon(option.group().equals("your app") ? AllIcons.FileTypes.Any_type
                    : option.group().equals("built-in") ? AllIcons.Nodes.Module : AllIcons.Nodes.PpLib)
                .withInsertHandler((context, chosen) -> {
                    Document document = context.getDocument();
                    int start = context.getStartOffset();
                    int end = context.getTailOffset();
                    int line = document.getLineEndOffset(document.getLineNumber(end));
                    String rest = document.getCharsSequence().subSequence(end, line).toString();
                    // replace what is left of an older name, keeping an `as` that is already there
                    int quote = rest.indexOf('"');
                    String after = quote >= 0 ? rest.substring(quote + 1) : "";
                    String tail = "\"" + (after.isBlank() && option.star() ? " as *" : after);
                    document.replaceString(end, line, tail);
                    if (!spot.quoted()) document.insertString(start, "\"");
                    context.getEditor().getCaretModel().moveToOffset(document.getLineEndOffset(document.getLineNumber(start)));
                });
            // your own files first, then packages, the framework and the built-in modules
            names.addElement(PrioritizedLookupElement.withPriority(item, -order++));
        }
        names.stopHere();
    }
}
