import { requireOptionalNativeModule, requireNativeView } from "expo";
import { useSyncExternalStore, type ReactNode } from "react";
import { Alert, Platform, Pressable, Text, View, type ViewProps } from "react-native";
import { GestureHandlerRootView } from "react-native-gesture-handler";
import { SafeAreaInsetsContext } from "react-native-safe-area-context";
import { useGT } from "gt-react-native";

const native =
  Platform.OS === "android"
    ? requireOptionalNativeModule<{
        supported: boolean;
        isActive(): boolean;
        enter(): Promise<void>;
        exit(): Promise<void>;
        addListener(
          name: string,
          callback: (event: { active: boolean; error?: string }) => void,
        ): { remove(): void };
      }>("T3XrWorkspace")
    : null;

export const XR_SUPPORTED = native?.supported === true;
const snapshot = () => native?.isActive() ?? false;
const subscribe = (notify: () => void) => {
  const subscription = native?.addListener("onMode", (event) => {
    if (event.error) Alert.alert("XR", event.error);
    notify();
  });
  return () => subscription?.remove();
};
export function useXrWorkspace() {
  return useSyncExternalStore(subscribe, snapshot, () => false);
}

const NativePanel = XR_SUPPORTED
  ? requireNativeView<ViewProps & { children: ReactNode; side: number; onPanelError: () => void }>(
      "T3XrWorkspace",
    )
  : null;

export function XrInspectorPanel({
  children,
  side = 1,
}: {
  readonly children: ReactNode;
  readonly side?: number;
}) {
  if (!NativePanel) return null;
  return (
    <NativePanel
      side={side}
      onPanelError={() => void native?.exit()}
      style={{ position: "absolute", width: 720, height: 800 }}
    >
      <GestureHandlerRootView style={{ width: 720, height: 800 }}>
        <SafeAreaInsetsContext value={{ top: 0, left: 0, bottom: 0, right: 0 }}>
          <View className="flex-1 bg-screen">{children}</View>
        </SafeAreaInsetsContext>
      </GestureHandlerRootView>
    </NativePanel>
  );
}

export function XrWorkspaceControl() {
  const gt = useGT();
  const active = useXrWorkspace();
  if (!XR_SUPPORTED) return null;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={active ? gt`Exit spatial workspace` : gt`Open spatial workspace`}
      onPress={() =>
        void (active ? native?.exit() : native?.enter())?.catch((error: unknown) =>
          Alert.alert("XR", String(error)),
        )
      }
      style={{ minHeight: 56, padding: 16, backgroundColor: "#17342f", alignItems: "center" }}
    >
      <Text style={{ color: "#ffffff", fontSize: 18 }}>
        {active ? gt`Exit spatial workspace` : gt`Open spatial workspace`}
      </Text>
    </Pressable>
  );
}
