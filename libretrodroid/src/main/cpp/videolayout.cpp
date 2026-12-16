/*
 *     Copyright (C) 2025  Filippo Scognamiglio
 *
 *     This program is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     This program is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

#include <cmath>

#include "videolayout.h"
#include "log.h"

namespace libretrodroid {

VideoLayout::VideoLayout(bool bottomLeftOrigin, float rotation, Rect viewportRect) :
    bottomLeftOrigin(bottomLeftOrigin),
    rotation(rotation),
    viewportRect(viewportRect)
{
    updateBuffers();
}

void VideoLayout::updateBuffers() {
    updateForegroundVertices();
    updateBackgroundVertices();
    updateRelativeForegroundBounds();
    updateTextureCoordinates();
}

void VideoLayout::updateForegroundVertices() {
    float cosTheta = cos(-rotation);
    float sinTheta = sin(-rotation);

    LOGD(
        "Computing foreground vertices from screen (%d x %d), content (%d x %d), aspect ratio (%f), integer scaling (%s), rotation (%f radians)",
        screenWidth,
        screenHeight,
        contentWidth,
        contentHeight,
        aspectRatio,
        integerScaling ? "true" : "false",
        rotation
    );

    float screenW = screenWidth * viewportRect.getWidth();
    float screenH = screenHeight * viewportRect.getHeight();

    float scaleX = viewportRect.getWidth();
    float scaleY = viewportRect.getHeight();

    unsigned drawnWidth = rotationSwapsAspect ? contentHeight : contentWidth;
    unsigned drawnHeight = rotationSwapsAspect ? contentWidth : contentHeight;

    if (integerScaling && drawnWidth > 0 && drawnHeight > 0 && screenW > 0 && screenH > 0) {
        // Integer scaling: find largest integer scale that fits
        int maxScaleX = static_cast<int>(screenW) / drawnWidth;
        int maxScaleY = static_cast<int>(screenH) / drawnHeight;
        int scale = std::min(maxScaleX, maxScaleY);
        if (scale >= 1) {
            float scaledWidth = drawnWidth * scale;
            float scaledHeight = drawnHeight * scale;
            scaleX = scaledWidth / screenW * viewportRect.getWidth();
            scaleY = scaledHeight / screenH * viewportRect.getHeight();
            LOGD("Integer scale: %dx (%f x %f)", scale, scaledWidth, scaledHeight);
        }
    } else if (screenW > 0 && screenH > 0 && aspectRatio > 0) {
        // Normal aspect ratio scaling
        float screenAspect = screenW / screenH;
        float contentAspect = rotationSwapsAspect ? 1.0F / aspectRatio : aspectRatio;

        if (contentAspect > screenAspect) {
            scaleY *= screenAspect / contentAspect;
        } else {
            scaleX *= contentAspect / screenAspect;
        }
    }

    float viewportXOffset = (viewportRect.getX() * 2.0f) - (1.0F - viewportRect.getWidth());
    float viewportYOffset = (viewportRect.getY() * 2.0f) - (1.0F - viewportRect.getHeight());
    float factorX = scaleX / (scaleX * fabs(cosTheta) + scaleY * fabs(sinTheta));
    float factorY = scaleY / (scaleX * fabs(sinTheta) + scaleY * fabs(cosTheta));

    float uv[4][2] = {
        { -1.0F, bottomLeftOrigin ? -1.0F : +1.0F },
        { -1.0F, bottomLeftOrigin ? +1.0F : -1.0F },
        { +1.0F, bottomLeftOrigin ? -1.0F : +1.0F },
        { +1.0F, bottomLeftOrigin ? +1.0F : -1.0F }
    };

    float rotatedQuad[4][2];
    for (int i = 0; i < 4; i++) {
        float u = uv[i][0];
        float v = uv[i][1];

        float origX = u * scaleX;
        float origY = v * scaleY;

        float rawX = origX * cosTheta - origY * sinTheta;
        float rawY = origX * sinTheta + origY * cosTheta;

        float finalX = rawX * factorX + viewportXOffset;
        float finalY = rawY * factorY - viewportYOffset;

        rotatedQuad[i][0] = finalX;
        rotatedQuad[i][1] = finalY;
    }

    foregroundVertices[0] = rotatedQuad[0][0];
    foregroundVertices[1] = rotatedQuad[0][1];

    foregroundVertices[2] = rotatedQuad[1][0];
    foregroundVertices[3] = rotatedQuad[1][1];

    foregroundVertices[4] = rotatedQuad[2][0];
    foregroundVertices[5] = rotatedQuad[2][1];

    foregroundVertices[6] = rotatedQuad[2][0];
    foregroundVertices[7] = rotatedQuad[2][1];

    foregroundVertices[8] = rotatedQuad[1][0];
    foregroundVertices[9] = rotatedQuad[1][1];

    foregroundVertices[10] = rotatedQuad[3][0];
    foregroundVertices[11] = rotatedQuad[3][1];
}

void VideoLayout::updateBackgroundVertices() {
    float cosTheta = cos(-rotation);
    float sinTheta = sin(-rotation);

    float uv[4][2] = {
        { -1.0F, bottomLeftOrigin ? -1.0F : +1.0F },
        { -1.0F, bottomLeftOrigin ? +1.0F : -1.0F },
        { +1.0F, bottomLeftOrigin ? -1.0F : +1.0F },
        { +1.0F, bottomLeftOrigin ? +1.0F : -1.0F }
    };

    float rotatedQuad[4][2];
    for (int i = 0; i < 4; i++) {
        float u = uv[i][0];
        float v = uv[i][1];

        rotatedQuad[i][0] = u * cosTheta - v * sinTheta;
        rotatedQuad[i][1] = u * sinTheta + v * cosTheta;
    }

    backgroundVertices[0] = rotatedQuad[0][0];
    backgroundVertices[1] = rotatedQuad[0][1];

    backgroundVertices[2] = rotatedQuad[1][0];
    backgroundVertices[3] = rotatedQuad[1][1];

    backgroundVertices[4] = rotatedQuad[2][0];
    backgroundVertices[5] = rotatedQuad[2][1];

    backgroundVertices[6] = rotatedQuad[2][0];
    backgroundVertices[7] = rotatedQuad[2][1];

    backgroundVertices[8] = rotatedQuad[1][0];
    backgroundVertices[9] = rotatedQuad[1][1];

    backgroundVertices[10] = rotatedQuad[3][0];
    backgroundVertices[11] = rotatedQuad[3][1];
}

void libretrodroid::VideoLayout::updateAspectRatio(float aspectRatio) {
    LOGD("Updated aspect ratio to : %f", aspectRatio);

    this->aspectRatio = aspectRatio;
    updateBuffers();
}

void libretrodroid::VideoLayout::updateScreenSize(unsigned int width,unsigned int height) {
    LOGD("Updating screen size: %d x %d", width, height);

    this->screenWidth = width;
    this->screenHeight = height;
    updateBuffers();
}

void libretrodroid::VideoLayout::updateContentSize(unsigned int width, unsigned int height) {
    if (this->contentWidth != width || this->contentHeight != height) {
        LOGD("Updating content size: %d x %d", width, height);
        this->contentWidth = width;
        this->contentHeight = height;
        if (integerScaling) {
            updateBuffers();
        }
    }
}

void libretrodroid::VideoLayout::setIntegerScaling(bool enabled) {
    if (this->integerScaling != enabled) {
        LOGD("Setting integer scaling: %s", enabled ? "true" : "false");
        this->integerScaling = enabled;
        updateBuffers();
    }
}

void libretrodroid::VideoLayout::updateViewportSize(Rect viewport) {
    LOGD(
        "Updating viewport size: (%f, %f, %f, %f)",
        viewport.getX(),
        viewport.getY(),
        viewport.getWidth(),
        viewport.getHeight()
    );

    this->viewportRect = viewport;
    updateBuffers();
}

void VideoLayout::updateRotation(float rotation, bool swapsAspect) {
    LOGD("Updated rotation to : %f (aspect swapped: %s)", rotation, swapsAspect ? "true" : "false");

    this->rotation = rotation;
    this->rotationSwapsAspect = swapsAspect;
    updateBuffers();
}

std::pair<float, float> VideoLayout::getRelativePosition(float touchX, float touchY) {
    float xMin = std::numeric_limits<float>::max();
    float xMax = std::numeric_limits<float>::lowest();
    float yMin = std::numeric_limits<float>::max();
    float yMax = std::numeric_limits<float>::lowest();

    for (size_t i = 0; i < foregroundVertices.size(); i += 2) {
        float x = foregroundVertices[i];
        float y = foregroundVertices[i + 1];
        xMin = std::min(xMin, x);
        xMax = std::max(xMax, x);
        yMin = std::min(yMin, -y);
        yMax = std::max(yMax, -y);
    }

    if (touchX < xMin || touchX > xMax || touchY < yMin || touchY > yMax) {
        return {-10.0f, -10.0f};
    }

    float relativeX = (touchX - xMin) / (xMax - xMin);
    float relativeY = (touchY - yMin) / (yMax - yMin);

    LOGD("Computed relative touch position: %.2f, %.2f", relativeX, relativeY);

    return {relativeX, relativeY};
}

void VideoLayout::updateRelativeForegroundBounds() {
    float xMin = std::numeric_limits<float>::max();
    float xMax = std::numeric_limits<float>::lowest();
    float yMin = std::numeric_limits<float>::max();
    float yMax = std::numeric_limits<float>::lowest();

    for (size_t i = 2; i < foregroundVertices.size(); i += 2) {
        xMin = std::min(xMin, foregroundVertices[i]);
        xMax = std::max(xMax, foregroundVertices[i]);
        yMin = std::min(yMin, (bottomLeftOrigin ? 1.0F : -1.0F) * foregroundVertices[i + 1]);
        yMax = std::max(yMax, (bottomLeftOrigin ? 1.0F : -1.0F) * foregroundVertices[i + 1]);
    }

    relativeForegroundBounds[0] = (xMin + 1.0F) / 2.0F;
    relativeForegroundBounds[1] = (yMin + 1.0F) / 2.0F;
    relativeForegroundBounds[2] = (xMax + 1.0F) / 2.0F;
    relativeForegroundBounds[3] = (yMax + 1.0F) / 2.0F;

    LOGD(
        "Computed relative foreground bounds: (%.2f, %.2f, %.2f, %.2f)",
        relativeForegroundBounds[0],
        relativeForegroundBounds[1],
        relativeForegroundBounds[2],
        relativeForegroundBounds[3]
    );
}

void VideoLayout::setTextureCrop(float left, float top, float right, float bottom) {
    LOGD("setTextureCrop: left=%.4f top=%.4f right=%.4f bottom=%.4f", left, top, right, bottom);
    this->cropLeft = left;
    this->cropTop = top;
    this->cropRight = right;
    this->cropBottom = bottom;
    updateTextureCoordinates();
}

/**
 * The hardware render target is allocated at the core's maximum framebuffer size, which can be
 * larger than the frame the core actually renders into it. These fractions keep the unused
 * margin out of the sampled region, on both axes: a core that changes its internal resolution
 * mid-session changes the used area, not the allocation.
 */
void VideoLayout::setHWFrameCrop(float left, float right, float top, float bottom) {
    if (this->hwCropLeft != left || this->hwCropRight != right ||
        this->hwCropTop != top || this->hwCropBottom != bottom) {
        LOGD("setHWFrameCrop: left=%.4f right=%.4f top=%.4f bottom=%.4f", left, right, top, bottom);
        this->hwCropLeft = left;
        this->hwCropRight = right;
        this->hwCropTop = top;
        this->hwCropBottom = bottom;
        updateTextureCoordinates();
    }
}

void VideoLayout::updateTextureCoordinates() {
    // A hardware core draws its frame into one corner of a much larger framebuffer, so the two
    // crops are not in the same units: the hw crop selects the frame, and the requested crop is a
    // fraction OF that frame. Added together instead, cropping half of a 400x480 frame that lives
    // in a 7200x4800 buffer runs the coordinates past each other and nothing is drawn at all.
    float usedU = 1.0F - hwCropLeft - hwCropRight;
    float usedV = 1.0F - hwCropTop - hwCropBottom;

    float u0 = hwCropLeft + cropLeft * usedU;
    float u1 = 1.0F - hwCropRight - cropRight * usedU;
    float v0 = hwCropTop + cropTop * usedV;
    float v1 = 1.0F - hwCropBottom - cropBottom * usedV;

    // Triangle 1: TL, BL, TR
    textureCoordinates[0] = u0;  textureCoordinates[1] = v0;
    textureCoordinates[2] = u0;  textureCoordinates[3] = v1;
    textureCoordinates[4] = u1;  textureCoordinates[5] = v0;

    // Triangle 2: TR, BL, BR
    textureCoordinates[6] = u1;  textureCoordinates[7] = v0;
    textureCoordinates[8] = u0;  textureCoordinates[9] = v1;
    textureCoordinates[10] = u1; textureCoordinates[11] = v1;

    fillQuadCoordinates(frameCoordinates, hwCropLeft, hwCropTop, 1.0F - hwCropRight, 1.0F - hwCropBottom);
    fillQuadCoordinates(cropCoordinates, cropLeft, cropTop, 1.0F - cropRight, 1.0F - cropBottom);
}

void VideoLayout::fillQuadCoordinates(std::array<float, 12>& target, float u0, float v0, float u1, float v1) {
    target = { u0, v0, u0, v1, u1, v0, u1, v0, u0, v1, u1, v1 };
}

int VideoLayout::getRotationQuarterTurns() const {
    long turns = std::lround(rotation / (static_cast<float>(M_PI) / 2.0F));
    return static_cast<int>(((turns % 4) + 4) % 4);
}

float VideoLayout::getRotatedAspectRatio() const {
    if (!rotationSwapsAspect || aspectRatio <= 0.0F) return aspectRatio;
    return 1.0F / aspectRatio;
}

}