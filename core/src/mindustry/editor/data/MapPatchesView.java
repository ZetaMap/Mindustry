package mindustry.editor.data;

import arc.*;
import arc.func.*;
import arc.scene.ui.TextButton.*;
import arc.scene.ui.layout.*;
import arc.util.*;
import arc.util.serialization.*;
import mindustry.*;
import mindustry.gen.*;
import mindustry.mod.data.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.*;

import static mindustry.Vars.*;

public class MapPatchesView implements AssetView{

    @Override
    public void buildButtons(MapAssetsDialog diag, Table buttons){
        buttons.button("@add", Icon.add, () -> showImport(diag, s -> {
            addPatch(s);
            diag.rebuild();
        })).size(190f, 64f);
    }

    @Override
    public void build(MapAssetsDialog diag, Table list){
        float h = 50f;

        var patches = state.data.getPatches();

        list.defaults().pad(4f);
        for(var patch : Structs.selectView(patches, patch -> diag.matchesSearch(patch.name))){
            int fields = countFields(patch.json);

            if(patch.warnings.size > 0){
                list.button(Icon.warning, Styles.graySquarei, iconMed, () -> {
                    BaseDialog dialog = new BaseDialog("@patch.errors");
                    dialog.cont.top().pane(p -> {
                        p.top();

                        for(var warning : patch.warnings){
                            p.table(Styles.grayPanel, in -> {
                                in.add(warning.replaceAll("\t", "  "), Styles.monoLabel).grow().wrap();
                            }).margin(6f).growX().pad(3f).row();
                        }
                    }).grow();
                    dialog.addCloseButton();
                    dialog.show();
                }).size(h);
            }else{
                list.add().size(h);
            }

            list.button((patch.name.isEmpty() ? "<unnamed>\n" : "[accent]" + patch.name + "\n") + "[lightgray][[" + Core.bundle.format("patch.fields", fields) + "]", Styles.grayt, () -> {
                BaseDialog dialog = new BaseDialog(Core.bundle.format("patch.set", patch.name.isEmpty() ? "<unnamed>" : patch.name));
                dialog.cont.top().pane(p -> {
                    p.top();
                    p.table(Styles.grayPanel, in -> {
                        in.add(patch.patch.replaceAll("\t", "  "), Styles.monoLabel).grow().wrap().left().labelAlign(Align.left);
                    }).margin(6f).growX().pad(5f).row();
                }).grow();
                dialog.addCloseButton();
                dialog.show();
            }).size(mobile ? 390f : 450f, h).margin(10f).with(b -> {
                b.getLabel().setAlignment(Align.left, Align.left);
            });

            list.button(Icon.copy, Styles.graySquarei, Vars.iconMed, () -> {
                Core.app.setClipboardText(patch.patch);
                ui.showInfoFade("@copied");
            }).size(h);

            list.button(Icon.refresh, Styles.graySquarei, Vars.iconMed, () -> {
                showImport(diag, str -> {
                    addPatch(str, patches.indexOf(patch));
                    diag.rebuild();
                });
            }).size(h);

            list.button(Icon.trash, Styles.graySquarei, iconMed, () -> {
                ui.showConfirm("@patch.delete.confirm",  () -> {
                    patches.remove(patch);
                    state.data.reloadPatches(patches);
                    diag.rebuild();
                });
            }).size(h);

            list.row();
        }

        if(list.getChildren().isEmpty()){
            list.add("@patch.none");
        }
    }

    void showImport(MapAssetsDialog diag, Cons<String> handler){
        //currently doesn't allow multi import because it could be replacing exactly 1 patch
        diag.showTextImport(handler, "json", "hjson", "json5");
    }

    void addPatch(String patch){
        addPatch(patch, -1);
    }

    void addPatch(String patch, int replaceIndex){
        var patches = state.data.getPatches();
        var oldPatches = patches.copy();

        try{
            Jval.read(patch); //validation

            if(replaceIndex == -1){
                patches.add(new PatchAsset(patch));
            }else{
                patches.set(replaceIndex, new PatchAsset(patch));
            }

            state.data.reloadPatches(patches);

        }catch(Exception e){
            patches.set(oldPatches);
            ui.showException("@patch.importerror", e);
        }
    }

    int countFields(Jval value){
        if(value.isObject() || value.isArray()){
            int sum = value.isObject() ? Structs.sum(value.asObject().values(), this::countFields) : value.asArray().sum(this::countFields);
            return Math.max(sum, 1);
        }else{
            return 1;
        }
    }
}
