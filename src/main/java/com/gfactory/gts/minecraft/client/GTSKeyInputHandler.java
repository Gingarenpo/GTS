package com.gfactory.gts.minecraft.client;

import com.gfactory.gts.common.GTSI18n;
import com.gfactory.gts.common.GTSPackLoader;
import com.gfactory.gts.minecraft.GTS;
import com.gfactory.gts.minecraft.tileentity.GTSTileEntity;
import com.gfactory.gts.minecraft.tileentity.GTSTileEntityTrafficArm;
import com.gfactory.gts.minecraft.tileentity.GTSTileEntityTrafficPole;
import com.gfactory.gts.pack.GTSPack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiYesNo;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * GTSの各キーが押された場合に呼び出されるメソッドをここで定義する
 * クライアント専用！
 */
public class GTSKeyInputHandler {

    /**
     * 作業中かどうかのフラグ（連打防止）
     */
    public boolean progress = false;

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        if (GTSKeyBindings.KEY_RELOAD.isPressed()) {
            Minecraft mc = Minecraft.getMinecraft();

            if (mc.world == null || mc.player == null || mc.currentScreen != null) {
                // そもそもワールドに入っていないのに呼ばれた場合や、GUIを開いているときなどに呼ばれた場合は無視
                return;
            }

            if (this.progress) {
                // ビジー！
                GTS.LOGGER.warn(new TextComponentTranslation("gts.message.chat.reload_busy"));
                mc.player.sendMessage(new TextComponentTranslation("gts.message.chat.reload_busy"));
                return;
            }


            this.progress = true;

            // リロード用の新しいインスタンスを作成
            GTSPackLoader newInstance = new GTSPackLoader();

            // 別スレッドで監視し、終了時のコールバックを記載する
            CompletableFuture.runAsync(() -> newInstance.reloadPacks(GTS.MOD_DIRECTORY, mc.player, mc.world.isRemote)).thenRun(() -> {
                mc.addScheduledTask(() -> {
                    // GTS.proxy.registerResourcePack(newInstance.getPacks());

                    // 現在のインスタンスと各パックを比較し、足りないパックがないかどうかをチェックする
                    GTSPackLoader original = GTS.LOADER;
                    List<String> missingPacks = new ArrayList<>();
                    for (GTSPack pack: original.getPacks()) {
                        // オリジナルのパックがない場合は警告GUIを出す
                        if (!newInstance.getPacks().contains(pack)) {
                            GTS.LOGGER.warn(new TextComponentTranslation("gts.message.chat.reload_missing_pack", pack.getName()));
                            missingPacks.add(pack.getName());
                        }
                    }
                    if (!missingPacks.isEmpty()) {
                        mc.addScheduledTask(() -> {
                            mc.displayGuiScreen(new GuiYesNo(
                                    (result, id) -> {
                                        if (result) {
                                            // はいを選ばれた場合
                                            GTS.LOADER = newInstance;
                                        }
                                        else {
                                            mc.player.sendMessage(new TextComponentTranslation("gts.message.chat.reload_cancel"));
                                        }
                                        this.progress = false;
                                        mc.displayGuiScreen(null);
                                    },
                                    GTSI18n.i18n("gts.message.chat.reload_missing_pack_title"),
                                    GTSI18n.i18n("gts.message.chat.reload_missing_pack", String.join(", ", missingPacks)),
                                    0
                            ));
                        });
                    }
                    else {
                        this.applyReload(original, newInstance, mc.world);
                        this.progress = false;
                    }
                });

            });
        }
    }

    /**
     * リロード時にメモリの増加が発生するため、ここで明示的に古いパックを消す
     * @param original
     * @param replacement
     */
    private void applyReload(
            GTSPackLoader original,
            GTSPackLoader replacement,
            World world
    ) {
        // 全TileEntityを走査し、そのTileEntityの参照先パックを入れ替える
        for (TileEntity t: world.loadedTileEntityList) {
            if (!(t instanceof GTSTileEntity)) continue; // GTSTileEntityのみを対象とする
            GTSTileEntity te = (GTSTileEntity) t;
            // GTSArmがDummyを継承しているためこれでは拾えない。したがって、GTSPoleからArmは無理やり拾う
            // ロジックを書きたくないのでループとして定義
            ArrayList<GTSTileEntity> ts = new ArrayList<>();
            ts.add(te);
            if (te instanceof GTSTileEntityTrafficPole) {
                // アームを追加する
                for (GTSTileEntityTrafficArm arm: ((GTSTileEntityTrafficPole) te).getJointArms()) {
                    ts.add(arm);
                }
            }
            for (GTSTileEntity tileEntity: ts) {
                boolean replaced = false;
                for (GTSPack pack: replacement.getPacks()) {
                    if (pack.equals(tileEntity.getPack())) {
                        // パックが同一の場合、そのパックで参照を置き換える
                        tileEntity.setPack(pack);
                        replaced = true;
                        break;
                    }
                }
                if (!replaced) {
                    // 置き換えができなかった！　警告を出してダミーモデルに置き換える
                    GTS.LOGGER.warn(GTSI18n.i18n("gts.warning.pack_not_found", tileEntity.getPack().getName()));
                }
            }
        }

        // ここで古いリソースの登録解除を行う（ただしダミーは据え置く）
        for (GTSPack pack: original.getPacks()) {
            if (pack.dummy()) continue;
            pack.dispose();
        }
        original.getPacks().clear();

        // 新しいパックに切り替える
        GTS.LOADER = replacement;

        // 新しいリソースを登録する
        GTS.proxy.registerResourcePack(
                replacement.getPacks()
        );

    }

}
