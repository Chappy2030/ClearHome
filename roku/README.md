# Clear Home for Roku

The same picture-first home screen, for the TCL Roku TV. Home shows your picture, the clock and
your first five channels; press **Down** to see every channel and input (HDMI, Live TV, AV) over
a dark shade, **Up** or **Back** to return. Press **OK** to open a channel. Press **\*** on a channel
to move it to the front (the first five are the home row). Back from home closes Clear Home.

Roku doesn't let channels replace its own Home screen, so Clear Home is a channel you open
(put it first in your Roku channel list so it's one press away). When you open another channel
from it and later press Home, you land on Roku's home screen, not Clear Home.

## Install (one time, about 5 minutes)

1. **Turn on developer mode on the Roku TV.** With the Roku remote, press:
   Home ×3, Up ×2, Right, Left, Right, Left, Right.
   Choose **Enable installer and restart**, accept the agreement, and **pick a password**
   (write it down). The TV restarts.
2. **Install Clear Home** from this PC (the TV's address is 192.168.6.170):

   ```powershell
   powershell -ExecutionPolicy Bypass -File Z:\ClearHome\roku\install.ps1 -Password YOUR_PASSWORD
   ```

   Or open http://192.168.6.170 in a browser, sign in as `rokudev` with your password,
   choose `Z:\ClearHome\roku\ClearHome-Roku.zip` and press **Install**.
3. Clear Home opens. It's now in the Roku channel list as **Clear Home**.

## Changing it

- Picture: put a picture in `Z:\ClearHome\backgrounds\`, run `roku\build.ps1`, then install again.
- The packaged zip is `roku\ClearHome-Roku.zip` (built by `build.ps1`; it includes your picture,
  so it isn't uploaded to GitHub).
