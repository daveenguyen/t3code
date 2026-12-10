import { useState } from "react";
import { XrInspectorPanel } from "../../native/xr-workspace";
import { InspectorPanes } from "./inspector-host";
import type { InspectorContent } from "./inspector-panes";

export function XrWorkspaceInspector(props: {
  readonly content: InspectorContent;
  readonly onClose: () => void;
}) {
  const [detailKey, setDetailKey] = useState("files");
  if (props.content.active !== "preview" && props.content.active !== detailKey) {
    setDetailKey(props.content.active);
  }
  const detailPanes = props.content.panes.filter((pane) => pane.key !== "preview");
  const previewPanes = props.content.panes.filter((pane) => pane.key === "preview");
  const active = detailPanes.some((pane) => pane.key === detailKey)
    ? detailKey
    : detailPanes[0]?.key;
  return (
    <>
      {active ? (
        <XrInspectorPanel side={1}>
          <InspectorPanes
            content={{ ...props.content, active, panes: detailPanes }}
            onClose={props.onClose}
          />
        </XrInspectorPanel>
      ) : null}
      {previewPanes.length > 0 ? (
        <XrInspectorPanel side={-1}>
          <InspectorPanes
            content={{ ...props.content, active: "preview", panes: previewPanes }}
            onClose={props.onClose}
          />
        </XrInspectorPanel>
      ) : null}
    </>
  );
}
