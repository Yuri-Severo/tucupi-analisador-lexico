import { Composition, Folder } from "remotion";
import { DURACAO_BACKTRACKING, VideoBacktracking } from "./Backtracking";
import { DURACAO_CYK, VideoCYK } from "./CYK";
import { FPS } from "./comum/tema";
import { DURACAO_PREDITIVO, VideoPreditivo } from "./Preditivo";

export const RemotionRoot: React.FC = () => {
  return (
    <Folder name="Tucupi-AV2">
      <Composition id="Preditivo" component={VideoPreditivo} durationInFrames={DURACAO_PREDITIVO} fps={FPS} width={1920} height={1080} />
      <Composition id="Backtracking" component={VideoBacktracking} durationInFrames={DURACAO_BACKTRACKING} fps={FPS} width={1920} height={1080} />
      <Composition id="CYK" component={VideoCYK} durationInFrames={DURACAO_CYK} fps={FPS} width={1920} height={1080} />
    </Folder>
  );
};
