package mindustry.editor.data;

import arc.*;
import arc.files.*;
import arc.func.*;
import arc.scene.ui.TextButton.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import arc.util.io.*;
import mindustry.*;
import mindustry.gen.*;
import mindustry.mod.data.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.*;

import java.io.*;

import static mindustry.Vars.*;

public class MapBundlesView implements AssetView{

    @Override
    public void build(MapAssetsDialog diag, Table list){
        float h = 50f;

        var bundles = state.data.getBundles();

        list.defaults().pad(4f);
        for(var bundle : Structs.selectView(bundles, bundle -> diag.matchesSearch(bundle.name))){
            Fi file = bundle.getCacheFile();

            if(file == null){
                list.button(Icon.warning, Styles.graySquarei, iconMed, () -> ui.showInfo("@asset.broken")).size(h);
            }else{
                list.add().size(h);
            }

            bundle.tryLoadCache();

            list.button(("[accent]" + bundle.name + "\n") + "[lightgray][[" + Core.bundle.format("bundle.lines", (bundle.cachedBundle == null ? null : bundle.cachedBundle.size)) + "]", Styles.grayt, () -> {
                BaseDialog dialog = new BaseDialog(bundle.name);
                dialog.cont.top().pane(p -> {
                    p.top();
                    p.table(Styles.grayPanel, in -> {
                        try{
                            in.add(file.readString().replaceAll("\t", "  "), Styles.monoLabel).grow().wrap().left().labelAlign(Align.left);
                        }catch(Exception e){
                            ui.showException(e);
                        }
                    }).margin(6f).growX().pad(5f).row();
                }).grow();
                dialog.addCloseButton();
                dialog.show();
            }).size(mobile ? 390f : 450f, h).margin(10f).with(b -> {
                b.getLabel().setAlignment(Align.left, Align.left);
            }).disabled(v -> file == null);

            list.button(Icon.refresh, Styles.graySquarei, Vars.iconMed, () -> diag.showTextImport(str -> {
                bundle.updateData(str.getBytes(Strings.utf8));
                diag.rebuild();
            }, "properties", "txt")).size(h);

            list.button(Icon.export, Styles.graySquarei, Vars.iconMed, () -> diag.showTextExport(file::readString, bundle.name, "properties", file::copyTo))
                .size(h).disabled(file == null);

            list.button(Icon.trash, Styles.graySquarei, iconMed, () -> {
                ui.showConfirm("@asset.delete.confirm",  () -> {
                    bundles.remove(bundle);
                    diag.rebuild();
                });
            }).size(h);

            list.row();
        }

        if(list.getChildren().isEmpty()){
            list.add("@patch.none");
        }
    }

    @Override
    public void buildButtons(MapAssetsDialog diag, Table buttons){
        buttons.button("@add", Icon.add, () -> {
            FileChooser.open("properties", "txt").submitMulti(files -> {
                for(var file : files){
                    String path = file.name();
                    String text = file.readString();
                    try{
                        if(state.data.hasAssetPath(DataAssetType.bundle, path)){
                            ui.showErrorMessage(Core.bundle.format("asset.bundle.exists", path));
                            continue;
                        }
                        var map = new StringMap();
                        PropertiesUtils.load(map, new StringReader(text));
                        byte[] bytes = text.getBytes(Strings.utf8);
                        BundleAsset bundle = new BundleAsset();
                        bundle.setPath(path);
                        bundle.updateData(bytes);
                        state.data.getBundles().add(bundle);
                    }catch(Exception e){
                        ui.showException(e);
                    }
                    diag.rebuild();
                }
            });
        }).size(190f, 64f);
    }

}
