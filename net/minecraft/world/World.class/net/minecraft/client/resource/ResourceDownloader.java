package net.minecraft.client.resource;

import net.minecraft.client.Minecraft;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.net.URL;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

public class ResourceDownloader extends Thread {
    public File resourcesDir;
    private Minecraft minecraft;
    private boolean stopped = false;

    public ResourceDownloader(File gameDir, Minecraft minecraft) {
        this.minecraft = minecraft;
        this.setName("Resource download thread");
        this.setDaemon(true);
        this.resourcesDir = new File(gameDir, "resources/");
        if (!this.resourcesDir.exists() && !this.resourcesDir.mkdirs()) {
            throw new RuntimeException(
                    "The working directory could not be created: " + this.resourcesDir);
        }
    }

    @Override
    public void run() {
        try {
            URL var1 = new URL("http://s3.amazonaws.com/MinecraftResources/");
            DocumentBuilderFactory var2 = DocumentBuilderFactory.newInstance();
            DocumentBuilder var3 = var2.newDocumentBuilder();
            Document var4 = var3.parse(var1.openStream());
            NodeList var5 = var4.getElementsByTagName("Contents");

            for (int var6 = 0; var6 < 2; var6++) {
                for (int var7 = 0; var7 < var5.getLength(); var7++) {
                    Node var8 = var5.item(var7);
                    if (var8.getNodeType() == 1) {
                        Element var9 = (Element) var8;
                        String var10 =
                                ((Element) var9.getElementsByTagName("Key").item(0))
                                        .getChildNodes()
                                        .item(0)
                                        .getNodeValue();
                        long var11 =
                                Long.parseLong(
                                        ((Element) var9.getElementsByTagName("Size").item(0))
                                                .getChildNodes()
                                                .item(0)
                                                .getNodeValue());
                        if (var11 > 0L) {
                            this.download(var1, var10, var11, var6);
                            if (this.stopped) {
                                return;
                            }
                        }
                    }
                }
            }
        } catch (Exception var13) {
            this.loadResources(this.resourcesDir, "");
            var13.printStackTrace();
        }
    }

    public void forceReload() {
        this.loadResources(this.resourcesDir, "");
    }

    private void loadResources(File dir, String prefix) {
        File[] var3 = dir.listFiles();

        for (int var4 = 0; var4 < var3.length; var4++) {
            if (var3[var4].isDirectory()) {
                this.loadResources(var3[var4], prefix + var3[var4].getName() + "/");
            } else {
                try {
                    this.minecraft.loadResource(prefix + var3[var4].getName(), var3[var4]);
                } catch (Exception var6) {
                    System.out.println("Failed to add " + prefix + var3[var4].getName());
                }
            }
        }
    }

    private void download(URL url, String name, long size, int pass) {
        try {
            int var6 = name.indexOf("/");
            String var7 = name.substring(0, var6);
            if (!var7.equals("sound") && !var7.equals("newsound")) {
                if (pass != 1) {
                    return;
                }
            } else if (pass != 0) {
                return;
            }

            File var8 = new File(this.resourcesDir, name);
            if (!var8.exists() || var8.length() != size) {
                var8.getParentFile().mkdirs();
                String var9 = name.replaceAll(" ", "%20");
                this.download(new URL(url, var9), var8, size);
                if (this.stopped) {
                    return;
                }
            }

            this.minecraft.loadResource(name, var8);
        } catch (Exception var10) {
            var10.printStackTrace();
        }
    }

    private void download(URL url, File dst, long size) {
        byte[] var5 = new byte[4096];
        DataInputStream var6 = new DataInputStream(url.openStream());
        DataOutputStream var7 = new DataOutputStream(new FileOutputStream(dst));
        int var8 = 0;

        while ((var8 = var6.read(var5)) >= 0) {
            var7.write(var5, 0, var8);
            if (this.stopped) {
                return;
            }
        }

        var6.close();
        var7.close();
    }

    public void shutdown() {
        this.stopped = true;
    }
}
