#!/system/bin/sh
# VoxPass Virtual Mic HAL Bridge — companion boot helper stub
# NOTE: Replace with your device-specific Audio HAL overlay or LSPosed hook integration.

MODDIR=${0%/*}
LOGFILE="/data/local/tmp/voxpass_hal_bridge.log"

echo "[voxpass-bridge] Boot stub started (moddir=$MODDIR)" >> "$LOGFILE"
echo "[voxpass-bridge] Waiting for abstract socket @voxpass_vmic_ipc (Mode 2 enabled in VoxPass Settings)." >> "$LOGFILE"
