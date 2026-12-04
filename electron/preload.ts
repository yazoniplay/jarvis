import { contextBridge } from "electron";

contextBridge.exposeInMainWorld("jarvis", {
  platform: process.platform,
  version: "0.1.0"
});